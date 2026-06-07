package com.mymeiri.rule;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.mymeiri.util.AppLogger;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mymeiri.R;
import com.mymeiri.rule.executor.CrawlExecutor;
import com.mymeiri.ui.fragment1.NewsItem;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.List;

/**
 * 爬虫规则管理页面 - 展示所有爬虫规则的列表
 * 支持：查看规则列表、搜索过滤、添加/编辑/删除/复制/运行规则、启用/禁用切换
 * 入口：从 Fragment3（Tab3）点击"爬虫规则"卡片跳转
 */
public class CrawlRuleListActivity extends AppCompatActivity {

    /** 规则列表 RecyclerView */
    private RecyclerView recyclerView;
    /** 列表适配器 */
    private CrawlRuleAdapter adapter;
    /** 规则数据管理（增删改查） */
    private RuleViewModel viewModel;
    /** 空状态布局（无规则时显示） */
    private View layoutEmpty;
    /** 搜索栏 */
    private View searchBar;
    /** 搜索输入框 */
    private EditText etSearch;
    /** 数据变化的观察者 */
    private Observer<List<CrawlRule>> rulesObserver;
    /** 当前正在观察的 LiveData（全部/搜索结果） */
    private LiveData<List<CrawlRule>> currentLiveData;

    /** 文件导出 launcher：创建 .json 文件并写入 */
    private final ActivityResultLauncher<String> exportFileLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"),
                    uri -> {
                        if (uri != null) {
                            exportRulesToFile(uri);
                        }
                    });

    /** 文件导入 launcher：选择 .json 文件并读取 */
    private final ActivityResultLauncher<String[]> importFileLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(),
                    uri -> {
                        if (uri != null) {
                            importRulesFromFile(uri);
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rule_list);

        // 返回按钮：关闭当前页面
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        // 搜索栏相关控件
        searchBar = findViewById(R.id.search_bar);
        etSearch = findViewById(R.id.et_search);
        View btnSearch = findViewById(R.id.btn_search);
        View btnSearchClose = findViewById(R.id.btn_search_close);

        // RecyclerView + 适配器：展示规则列表
        recyclerView = findViewById(R.id.recycler_rules);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        adapter = new CrawlRuleAdapter();
        recyclerView.setAdapter(adapter);

        // 空状态布局：列表为空时显示蜘蛛图标和提示文字
        layoutEmpty = findViewById(R.id.layout_empty);

        // ViewModel：管理规则数据的增删改查
        viewModel = new ViewModelProvider(this).get(RuleViewModel.class);

        // 初始观察全部规则（LiveData 自动监听数据变化刷新 UI）
        rulesObserver = rules -> {
            adapter.submitList(rules);
            layoutEmpty.setVisibility(rules == null || rules.isEmpty() ? View.VISIBLE : View.GONE);
        };
        currentLiveData = viewModel.getAllRules();
        currentLiveData.observe(this, rulesObserver);

        // 搜索按钮：切换搜索栏显示/隐藏
        btnSearch.setOnClickListener(v -> {
            boolean visible = searchBar.getVisibility() != View.VISIBLE;
            searchBar.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible) {
                etSearch.requestFocus();
            } else {
                etSearch.setText("");
                resetToAllRules();
            }
        });

        // 关闭搜索按钮：隐藏搜索栏并重置为全部规则
        btnSearchClose.setOnClickListener(v -> {
            searchBar.setVisibility(View.GONE);
            etSearch.setText("");
            resetToAllRules();
        });

        // 实时搜索监听：输入内容变化时自动过滤
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String keyword = s.toString().trim();
                if (keyword.isEmpty()) {
                    resetToAllRules();
                } else {
                    if (currentLiveData != null) {
                        currentLiveData.removeObserver(rulesObserver);
                    }
                    currentLiveData = viewModel.search(keyword);
                    currentLiveData.observe(CrawlRuleListActivity.this, rulesObserver);
                }
            }
        });

        // 列表项事件：编辑、删除、运行、复制、开关
        adapter.setOnItemClickListener(new CrawlRuleAdapter.OnItemClickListener() {
            @Override
            public void onEdit(CrawlRule rule, int position) {
                // 点击行 -> 弹出编辑弹窗
                showEditDialog(rule);
            }

            @Override
            public void onDelete(CrawlRule rule, int position) {
                // 长按 -> 弹出确认删除弹窗
                new AlertDialog.Builder(CrawlRuleListActivity.this)
                        .setTitle(R.string.rule_delete_title)
                        .setMessage(getString(R.string.rule_delete_msg, rule.getName()))
                        .setPositiveButton(R.string.rule_delete_confirm, (dialog, which) -> {
                            viewModel.delete(rule);
                            Toast.makeText(CrawlRuleListActivity.this,
                                    R.string.rule_deleted, Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton(R.string.rule_cancel, null)
                        .show();
            }

            @Override
            public void onRun(CrawlRule rule, int position) {
                // 点击运行按钮 -> 执行爬取
                runRule(rule);
            }

            @Override
            public void onCopy(CrawlRule rule, int position) {
                // 点击复制按钮 -> 深拷贝规则
                viewModel.duplicate(rule);
                Toast.makeText(CrawlRuleListActivity.this,
                        R.string.rule_copied, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onAddToHome(CrawlRule rule, int position) {
                String tabName = rule.getTargetTab() != null && !rule.getTargetTab().isEmpty()
                        ? rule.getTargetTab() : rule.getName();

                // 先启用规则（syncTabsWithRules 只对启用规则创建 Tab）
                if (!rule.isEnabled()) {
                    rule.setEnabled(true);
                    viewModel.update(rule);
                }

                // 搜索模式的规则：URL 不完整没有关键词不能爬，回到首页就自动创建 Tab
                if (rule.isSearchEnabled()) {
                    Toast.makeText(CrawlRuleListActivity.this,
                            "已添加到首页 Tab「" + tabName + "」（搜索模式，回到首页即可见）",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                // 普通规则：执行爬取，结果缓存供 Fragment1 读取
                Toast.makeText(CrawlRuleListActivity.this,
                        "正在执行: " + rule.getName(), Toast.LENGTH_SHORT).show();
                CrawlExecutor.execute(
                        rule.getUrl(), rule.getSelectorType(),
                        rule.getItemSelector(), rule.getTitleSelector(),
                        rule.getLinkSelector(), rule.getImageSelector(),
                        rule.getTimeSelector(), rule.getSummarySelector(),
                        rule.getHeaders(), rule.isContentIsJson(),
                        rule.getContentJsonArrayPath(),
                        buildDetailSelectorsJson(rule),
                        rule.isExtractEnabled(),
                        rule.getExtractStartDelimiter(),
                        rule.getExtractEndDelimiter(),
                        rule.isWbiSignEnabled(),
                        rule.getRequestDelay(),
                        rule.getMaxResults(),
                        rule.getUserAgents(),
                        rule.isPaginationEnabled(),
                        rule.getPaginationParamName(),
                        rule.getPaginationMaxPages(),
                        rule.isPaginationDedupByTitle(),
                        new CrawlExecutor.Callback() {
                            @Override
                            public void onSuccess(List<NewsItem> items) {
                                CrawlResultCache.put(tabName, items);
                                runOnUiThread(() -> Toast.makeText(CrawlRuleListActivity.this,
                                        "已添加到首页 Tab「" + tabName + "」(" + items.size() + "条)",
                                        Toast.LENGTH_LONG).show());
                            }

                            @Override
                            public void onError(String errorMessage) {
                                runOnUiThread(() -> Toast.makeText(CrawlRuleListActivity.this,
                                        "添加失败: " + errorMessage, Toast.LENGTH_LONG).show());
                            }
                        });
            }

            @Override
            public void onToggle(CrawlRule rule, int position, boolean enabled) {
                // 切换开关 -> 更新启用状态
                rule.setEnabled(enabled);
                viewModel.update(rule);
            }
        });

        // FAB 添加按钮：弹出新建规则弹窗（null 表示新建）
        findViewById(R.id.fab_add_rule).setOnClickListener(v -> showEditDialog(null));

        // 导入按钮：弹出 JSON 导入弹窗
        findViewById(R.id.btn_import).setOnClickListener(v -> showImportDialog());

        // 导出按钮：弹出 JSON 导出弹窗
        findViewById(R.id.btn_export).setOnClickListener(v -> showExportDialog());
    }

    /**
     * 重置 LiveData 观察为显示全部规则
     * （搜索时调用此方法清除搜索过滤）
     */
    private void resetToAllRules() {
        if (currentLiveData != null) {
            currentLiveData.removeObserver(rulesObserver);
        }
        currentLiveData = viewModel.getAllRules();
        currentLiveData.observe(this, rulesObserver);
    }

    /**
     * 弹出编辑/新建规则弹窗（BottomSheetDialogFragment）
     * @param rule 已有规则（编辑模式）或 null（新建模式）
     */
    private void showEditDialog(CrawlRule rule) {
        EditRuleDialog dialog = EditRuleDialog.newInstance(rule, savedRule -> {
            if (rule == null) {
                viewModel.insert(savedRule);
                Toast.makeText(this, R.string.rule_added, Toast.LENGTH_SHORT).show();
            } else {
                viewModel.update(savedRule);
                Toast.makeText(this, R.string.rule_updated, Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show(getSupportFragmentManager(), "EditRule");
    }

    /**
     * 执行爬取规则
     * 调用 CrawlExecutor 在新线程中爬取，通过回调更新运行统计和状态
     */
    private void runRule(CrawlRule rule) {
        String msg = getString(R.string.rule_running, rule.getName());
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();

        CrawlExecutor.execute(
                rule.getUrl(),
                rule.getSelectorType(),
                rule.getItemSelector(),
                rule.getTitleSelector(),
                rule.getLinkSelector(),
                rule.getImageSelector(),
                rule.getTimeSelector(),
                rule.getSummarySelector(),
                rule.getHeaders(),
                rule.isContentIsJson(),
                rule.getContentJsonArrayPath(),
                buildDetailSelectorsJson(rule),
                rule.isExtractEnabled(),
                rule.getExtractStartDelimiter(),
                rule.getExtractEndDelimiter(),
                rule.isWbiSignEnabled(),
                rule.getRequestDelay(),
                rule.getMaxResults(),
                rule.getUserAgents(),
                rule.isPaginationEnabled(),
                rule.getPaginationParamName(),
                rule.getPaginationMaxPages(),
                rule.isPaginationDedupByTitle(),
                new CrawlExecutor.Callback() {
                    @Override
                    public void onSuccess(List<com.mymeiri.ui.fragment1.NewsItem> items) {
                        // 爬取成功：更新上次运行时间、次数、结果摘要
                        runOnUiThread(() -> {
                            rule.setLastRunTime(System.currentTimeMillis());
                            rule.setRunCount(rule.getRunCount() + 1);
                            rule.setLastRunSummary("成功(" + items.size() + "条)");
                            viewModel.update(rule);
                            Toast.makeText(CrawlRuleListActivity.this,
                                    getString(R.string.rule_success, items.size()),
                                    Toast.LENGTH_LONG).show();
                        });
                    }

                    @Override
                    public void onError(String errorMessage) {
                        // 爬取失败：记录错误信息
                        runOnUiThread(() -> {
                            rule.setLastRunTime(System.currentTimeMillis());
                            rule.setRunCount(rule.getRunCount() + 1);
                            rule.setLastRunSummary("失败: " + errorMessage);
                            viewModel.update(rule);
                            Toast.makeText(CrawlRuleListActivity.this,
                                    errorMessage, Toast.LENGTH_LONG).show();
                        });
                    }
                }
        );
    }

    // ==================== JSON 导入 ====================

    /**
     * 弹出 JSON 导入弹窗：粘贴 JSON → 解析 → 导入
     */
    private void showImportDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.rule_import_title);

        // 主布局：EditText + 格式说明按钮
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        final EditText etJson = new EditText(this);
        etJson.setHint(R.string.rule_import_hint);
        etJson.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etJson.setMinLines(10);
        etJson.setMaxLines(20);
        etJson.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        etJson.setTextSize(13);
        etJson.setBackgroundResource(R.drawable.bg_edit_text);
        etJson.setPadding(12, 12, 12, 12);
        layout.addView(etJson, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        // 底部按钮行：粘贴 + 格式说明
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView btnPaste = new TextView(this);
        btnPaste.setText(R.string.rule_import_paste);
        btnPaste.setTextColor(getColor(R.color.primary));
        btnPaste.setTextSize(14);
        btnPaste.setPadding(0, 12, 24, 4);
        btnPaste.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
                CharSequence text = item.getText();
                if (text != null) {
                    etJson.setText(text);
                    etJson.setSelection(text.length());
                } else {
                    Toast.makeText(this, "剪贴板中没有文本内容", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "剪贴板为空", Toast.LENGTH_SHORT).show();
            }
        });
        btnRow.addView(btnPaste);

        TextView btnFormat = new TextView(this);
        btnFormat.setText(R.string.rule_import_format_example);
        btnFormat.setTextColor(getColor(R.color.primary));
        btnFormat.setTextSize(14);
        btnFormat.setPadding(0, 12, 0, 4);
        btnFormat.setOnClickListener(v -> showFormatExampleDialog());
        btnRow.addView(btnFormat);

        // 从文件导入按钮
        TextView btnFileImport = new TextView(this);
        btnFileImport.setText("从文件导入");
        btnFileImport.setTextColor(getColor(R.color.primary));
        btnFileImport.setTextSize(14);
        btnFileImport.setPadding(24, 12, 0, 4);
        btnFileImport.setOnClickListener(v -> importFileLauncher.launch(new String[]{"application/json", "*/*"}));
        btnRow.addView(btnFileImport);

        layout.addView(btnRow);

        builder.setView(layout);

        builder.setPositiveButton(R.string.rule_import_btn, (dialog, which) -> {
            String json = etJson.getText().toString().trim();
            if (json.isEmpty()) {
                Toast.makeText(this, R.string.rule_import_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            doImport(json);
        });
        builder.setNegativeButton(R.string.rule_cancel, null);
        builder.show();
    }

    /** 执行导入并显示结果 */
    private void doImport(String json) {
        RuleViewModel.ImportResult result = viewModel.importFromJson(json);
        if (result.error != null) {
            // JSON 解析失败
            new AlertDialog.Builder(this)
                    .setTitle(R.string.rule_import_title)
                    .setMessage(getString(R.string.rule_import_invalid_json, result.error))
                    .setPositiveButton(R.string.rule_cancel, null)
                    .show();
        } else if (result.success == 0) {
            Toast.makeText(this, R.string.rule_import_empty, Toast.LENGTH_SHORT).show();
        } else if (result.skipped == 0) {
            Toast.makeText(this,
                    getString(R.string.rule_import_success, result.success),
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this,
                    getString(R.string.rule_import_partial, result.success, result.skipped),
                    Toast.LENGTH_LONG).show();
        }

        // 如果有继承警告，弹窗显示
        if (result.hasWarnings()) {
            StringBuilder msg = new StringBuilder();
            msg.append("以下规则的父规则继承可能存在问题：\n\n");
            for (String w : result.warnings) {
                msg.append("• ").append(w).append("\n");
            }
            new AlertDialog.Builder(this)
                    .setTitle("导入警告")
                    .setMessage(msg.toString())
                    .setPositiveButton(R.string.rule_cancel, null)
                    .show();
        }
    }

    /** 展示 JSON 格式说明弹窗 */
    private void showFormatExampleDialog() {
        String example = "[\n" +
                "  {\n" +
                "    \"name\": \"科技新闻\",\n" +
                "    \"url\": \"https://example.com/tech\",\n" +
                "    \"selectorType\": \"css\",\n" +
                "    \"itemSelector\": \".news-item\",\n" +
                "    \"titleSelector\": \"h2 a\",\n" +
                "    \"linkSelector\": \"a\",\n" +
                "    \"imageSelector\": \"img\",\n" +
                "    \"timeSelector\": \".time\",\n" +
                "    \"summarySelector\": \".desc\",\n" +
                "    \"targetTab\": \"科技\",\n" +
                "    \"headers\": \"{\\\"User-Agent\\\":\\\"...\\\"}\"\n" +
                "  },\n" +
                "  {\n" +
                "    \"name\": \"体育新闻\",\n" +
                "    \"url\": \"https://example.com/sports\",\n" +
                "    \"selectorType\": \"json\",\n" +
                "    \"itemSelector\": \"data.list\",\n" +
                "    \"titleSelector\": \"title\",\n" +
                "    \"linkSelector\": \"url\",\n" +
                "    \"imageSelector\": \"cover\",\n" +
                "    \"timeSelector\": \"publish_time\",\n" +
                "    \"targetTab\": \"体育\"\n" +
                "  }\n" +
                "]";

        new AlertDialog.Builder(this)
                .setTitle("JSON 格式说明")
                .setMessage("必填字段: name, url, itemSelector, titleSelector, linkSelector\n\n"
                        + "可选字段: selectorType(默认css), imageSelector, timeSelector, "
                        + "summarySelector, targetTab, headers, userAgents, "
                        + "paginationEnabled, paginationParamName, paginationMaxPages, "
                        + "paginationDedupByTitle, extendsRuleName\n\n"
                        + "示例:\n" + example)
                .setPositiveButton(R.string.rule_cancel, null)
                .setNeutralButton("复制示例", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        ClipData clip = ClipData.newPlainText("rule_import_example", example);
                        cm.setPrimaryClip(clip);
                        Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    // ==================== JSON 导出 ====================

    /**
     * 弹出导出弹窗：所有规则序列化为 JSON，支持复制和分享
     */
    private void showExportDialog() {
        List<CrawlRule> rules = viewModel.getAllRules().getValue();
        if (rules == null || rules.isEmpty()) {
            Toast.makeText(this, R.string.rule_export_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        // 使用 Gson 美化输出
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        String json = gson.toJson(rules);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.rule_export_count, rules.size()));

        // 可滚动的只读文本框
        final EditText etJson = new EditText(this);
        etJson.setText(json);
        etJson.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etJson.setFocusable(false);
        etJson.setTextSize(13);
        etJson.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        etJson.setBackgroundResource(R.drawable.bg_edit_text);
        etJson.setPadding(12, 12, 12, 12);
        etJson.setMinLines(8);
        etJson.setMaxLines(20);
        builder.setView(etJson);

        builder.setPositiveButton(R.string.rule_export_copy, (dialog, which) -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                ClipData clip = ClipData.newPlainText("rule_export", json);
                cm.setPrimaryClip(clip);
                Toast.makeText(this, R.string.rule_export_copied, Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNeutralButton(R.string.rule_export_share, (dialog, which) -> {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, json);
            share.putExtra(Intent.EXTRA_SUBJECT, "爬虫规则导出");
            startActivity(Intent.createChooser(share, "分享规则"));
        });

        builder.setNegativeButton("导出到文件", (dialog, which) -> {
            exportFileLauncher.launch("crawl_rules.json");
        });
        builder.show();
    }

    /** 将规则写入用户选择的文件 */
    private void exportRulesToFile(Uri uri) {
        List<CrawlRule> rules = viewModel.getAllRules().getValue();
        if (rules == null || rules.isEmpty()) {
            Toast.makeText(this, R.string.rule_export_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            String json = gson.toJson(rules);
            OutputStreamWriter writer = new OutputStreamWriter(getContentResolver().openOutputStream(uri));
            writer.write(json);
            writer.flush();
            writer.close();
            Toast.makeText(this, "导出成功（" + rules.size() + "条规则）", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            AppLogger.e("RuleList", "导出规则失败", e);
            Toast.makeText(this, "导出失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** 从用户选择的文件读取并导入规则 */
    private void importRulesFromFile(Uri uri) {
        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(getContentResolver().openInputStream(uri)));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
            doImport(sb.toString().trim());
        } catch (Exception e) {
            AppLogger.e("RuleList", "导入规则读取文件失败", e);
            Toast.makeText(this, "读取文件失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** 将规则中的详情页选择器字段构建为 JSON 字符串 */
    private String buildDetailSelectorsJson(CrawlRule rule) {
        StringBuilder sb = new StringBuilder("{");
        boolean hasContent = false;

        if (rule.getDetailContentSelector() != null && !rule.getDetailContentSelector().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"content\":\"").append(escapeJson(rule.getDetailContentSelector())).append("\"");
            hasContent = true;
        }
        if (rule.getDetailTitleSelector() != null && !rule.getDetailTitleSelector().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"title\":\"").append(escapeJson(rule.getDetailTitleSelector())).append("\"");
            hasContent = true;
        }
        if (rule.getDetailTimeSelector() != null && !rule.getDetailTimeSelector().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"time\":\"").append(escapeJson(rule.getDetailTimeSelector())).append("\"");
            hasContent = true;
        }
        if (rule.getDetailImageSelector() != null && !rule.getDetailImageSelector().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"image\":\"").append(escapeJson(rule.getDetailImageSelector())).append("\"");
            hasContent = true;
        }
        // 视频选择器
        if (rule.getDetailVideoSelector() != null && !rule.getDetailVideoSelector().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"video\":\"").append(escapeJson(rule.getDetailVideoSelector())).append("\"");
            hasContent = true;
        }
        if (rule.getSelectorType() != null) {
            if (hasContent) sb.append(",");
            sb.append("\"selectorType\":\"").append(escapeJson(rule.getSelectorType())).append("\"");
            hasContent = true;
        }
        
        // 详情页独立选择器类型（如有单独设置）
        if (rule.getDetailSelectorType() != null && !rule.getDetailSelectorType().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"detailSelectorType\":\"").append(escapeJson(rule.getDetailSelectorType())).append("\"");
            hasContent = true;
        }
        
        // 详情页字符串截取配置
        if (rule.isDetailExtractEnabled()) {
            if (hasContent) sb.append(",");
            sb.append("\"extractEnabled\":true");
            hasContent = true;
            if (rule.getDetailExtractStartDelimiter() != null && !rule.getDetailExtractStartDelimiter().isEmpty()) {
                sb.append(",\"extractStart\":\"").append(escapeJson(rule.getDetailExtractStartDelimiter())).append("\"");
            }
            if (rule.getDetailExtractEndDelimiter() != null && !rule.getDetailExtractEndDelimiter().isEmpty()) {
                sb.append(",\"extractEnd\":\"").append(escapeJson(rule.getDetailExtractEndDelimiter())).append("\"");
            }
        }

        // 自定义请求头（用于 B站 API 调用等）
        if (rule.getHeaders() != null && !rule.getHeaders().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"headers\":\"").append(escapeJson(rule.getHeaders())).append("\"");
            hasContent = true;
        }

        // 详情页过滤选择器
        if (rule.getDetailFilterSelectors() != null && !rule.getDetailFilterSelectors().isEmpty()) {
            if (hasContent) sb.append(",");
            sb.append("\"filterSelectors\":\"").append(escapeJson(rule.getDetailFilterSelectors())).append("\"");
            hasContent = true;
        }

        // 详情页字符串截取模式
        if (rule.isDetailExtractEnabled()) {
            if (hasContent) sb.append(",");
            sb.append("\"extractEnabled\":true");
            hasContent = true;
            if (rule.getDetailExtractStartDelimiter() != null && !rule.getDetailExtractStartDelimiter().isEmpty()) {
                sb.append(",\"extractStart\":\"")
                        .append(escapeJson(rule.getDetailExtractStartDelimiter())).append("\"");
            }
            if (rule.getDetailExtractEndDelimiter() != null && !rule.getDetailExtractEndDelimiter().isEmpty()) {
                sb.append(",\"extractEnd\":\"")
                        .append(escapeJson(rule.getDetailExtractEndDelimiter())).append("\"");
            }
        }

        sb.append("}");
        return hasContent ? sb.toString() : null;
    }

    /** JSON 字符串转义 */
    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
