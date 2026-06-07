package com.mymeiri.ui.fragment1;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mymeiri.R;
import com.mymeiri.rule.CrawlRule;
import com.mymeiri.rule.executor.CrawlExecutor;
import com.mymeiri.util.AppLogger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 首页 Tab - 新闻浏览主界面
 * 使用 ViewPager2 + TabLayout 实现多标签页滑动切换
 * 每个标签页是一个 PageFragment，显示一个新闻列表
 * 标签页数据由 Fragment1ViewModel 管理，与爬虫规则同步
 * 回到首页时自动根据当前规则列表刷新 Tab
 */
public class Fragment1 extends Fragment {

    /** SharedPreferences 名称（与 RuleViewModel 保持一致） */
    private static final String RULES_PREFS = "crawl_rules";
    private static final String RULES_KEY = "rules_list";
    /** Tab 排序持久化 */
    private static final String TAB_ORDER_KEY = "tab_order";

    private ViewPager2 viewPager;
    private TabLayout tabLayout;
    private PageAdapter adapter;
    private Fragment1ViewModel viewModel;
    private View btnReorder;
    private final Gson gson = new Gson();
    /** 上次同步时的规则 JSON，用于判断规则是否被修改过 */
    private String lastRulesJson;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_fragment1, container, false);

        viewModel = new ViewModelProvider(this).get(Fragment1ViewModel.class);
        tabLayout = root.findViewById(R.id.tab_layout);
        viewPager = root.findViewById(R.id.view_pager);
        btnReorder = root.findViewById(R.id.btn_reorder);

        setupViewPager();
        observeData();
        setupTabLongPress();
        setupReorderButton();

        // 首次加载：同步 Tab 并自动爬取
        lastRulesJson = loadRulesJson();
        syncTabsWithRules();

        return root;
    }

    /** 设置 ViewPager2 和 TabLayout 之间的联动 */
    private void setupViewPager() {
        adapter = new PageAdapter(this);
        viewPager.setAdapter(adapter);

        new TabLayoutMediator(tabLayout, viewPager, true,
                (tab, position) -> tab.setText(adapter.getPageTitle(position))
        ).attach();

        viewPager.setCurrentItem(0, false);
    }

    /** 监听 ViewModel 数据变化，自动同步页面和 Tab 标题 */
    private void observeData() {
        viewModel.getPageList().observe(getViewLifecycleOwner(), pageItems -> {
            if (pageItems == null) return;
            adapter.syncData(pageItems);
            for (int i = 0; i < tabLayout.getTabCount(); i++) {
                TabLayout.Tab tab = tabLayout.getTabAt(i);
                if (tab != null) {
                    tab.setText(adapter.getPageTitle(i));
                }
            }
            // 至少 2 个 Tab 才显示排序按钮
            btnReorder.setVisibility(pageItems.size() >= 2 ? View.VISIBLE : View.GONE);
        });
    }

    /** 长按 Tab 弹出删除确认 */
    private void setupTabLongPress() {
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) {}

            @Override public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                showDeleteTabDialog(tab.getPosition());
            }
        });

        tabLayout.addOnLayoutChangeListener((v, left, top, right, bottom,
                                             oldLeft, oldTop, oldRight, oldBottom) -> {
            for (int i = 0; i < tabLayout.getTabCount(); i++) {
                View tabView = ((ViewGroup) tabLayout.getChildAt(0)).getChildAt(i);
                if (tabView != null) {
                    final int position = i;
                    tabView.setOnLongClickListener(v1 -> {
                        showDeleteTabDialog(position);
                        return true;
                    });
                }
            }
        });
    }

    /** 弹出删除 Tab 确认框 */
    private void showDeleteTabDialog(int position) {
        List<Fragment1ViewModel.PageItem> pages = viewModel.getPageList().getValue();
        if (pages == null || position < 0 || position >= pages.size()) return;

        String tabName = pages.get(position).getTitle();
        new AlertDialog.Builder(requireContext())
                .setTitle("删除页面")
                .setMessage("确定要删除 \"" + tabName + "\" 吗？")
                .setPositiveButton("删除", (dialog, which) -> {
                    viewModel.removePage(position);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ==================== Tab 排序 ====================

    /** 设置排序按钮点击事件 */
    private void setupReorderButton() {
        btnReorder.setOnClickListener(v -> showReorderDialog());
    }

    /** 弹出 Tab 排序弹窗：↑↓ 移动调整顺序 */
    private void showReorderDialog() {
        List<Fragment1ViewModel.PageItem> pages = viewModel.getPageList().getValue();
        if (pages == null || pages.size() < 2) return;

        // 构建列表条目：每个条目显示序号 + 名称 + ↑↓ 按钮
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        final List<Fragment1ViewModel.PageItem> workingList = new ArrayList<>(pages);

        LinearLayout[] itemViews = new LinearLayout[workingList.size()];
        refreshReorderList(layout, workingList, itemViews);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("调整 Tab 顺序")
                .setView(layout)
                .setPositiveButton("完成", (d, which) -> {
                    // 将调整后的顺序写回 ViewModel
                    for (int i = 0; i < workingList.size(); i++) {
                        String title = workingList.get(i).getTitle();
                        int currentPos = findPagePosition(title);
                        if (currentPos != i) {
                            viewModel.movePage(currentPos, i);
                        }
                    }
                    // 持久化保存 Tab 顺序
                    saveTabOrder(workingList);
                })
                .setNegativeButton("取消", null)
                .show();

        // 重新整理 / 上下移动交互
        for (int i = 0; i < workingList.size(); i++) {
            final int index = i;
            TextView btnUp = itemViews[i].findViewWithTag("up_" + index);
            TextView btnDown = itemViews[i].findViewWithTag("down_" + index);
            if (btnUp != null) {
                btnUp.setOnClickListener(v -> {
                    if (index > 0) {
                        swapReorderItems(workingList, itemViews, index, index - 1);
                        refreshReorderList(layout, workingList, itemViews);
                        // 重新绑定点击事件
                        rebindReorderButtons(workingList, itemViews, layout, dialog);
                    }
                });
            }
            if (btnDown != null) {
                btnDown.setOnClickListener(v -> {
                    if (index < workingList.size() - 1) {
                        swapReorderItems(workingList, itemViews, index, index + 1);
                        refreshReorderList(layout, workingList, itemViews);
                        rebindReorderButtons(workingList, itemViews, layout, dialog);
                    }
                });
            }
        }
    }

    private void swapReorderItems(List<Fragment1ViewModel.PageItem> list,
                                   LinearLayout[] views, int a, int b) {
        Fragment1ViewModel.PageItem temp = list.get(a);
        list.set(a, list.get(b));
        list.set(b, temp);
    }

    private void refreshReorderList(LinearLayout layout,
                                     List<Fragment1ViewModel.PageItem> items,
                                     LinearLayout[] views) {
        layout.removeAllViews();
        for (int i = 0; i < items.size(); i++) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 8, 0, 8);

            // 序号
            TextView tvIndex = new TextView(requireContext());
            tvIndex.setText((i + 1) + ".");
            tvIndex.setTextSize(16);
            tvIndex.setTextColor(0xFF666666);
            tvIndex.setWidth(48);
            row.addView(tvIndex);

            // Tab 名称
            TextView tvName = new TextView(requireContext());
            tvName.setText(items.get(i).getTitle());
            tvName.setTextSize(16);
            tvName.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            row.addView(tvName);

            // ↑ 按钮
            TextView btnUp = new TextView(requireContext());
            btnUp.setText("↑");
            btnUp.setTextSize(20);
            btnUp.setTextColor(0xFF4CAF50);
            btnUp.setPadding(12, 4, 12, 4);
            btnUp.setTag("up_" + i);
            btnUp.setEnabled(i > 0);
            btnUp.setAlpha(i > 0 ? 1.0f : 0.3f);
            row.addView(btnUp);

            // ↓ 按钮
            TextView btnDown = new TextView(requireContext());
            btnDown.setText("↓");
            btnDown.setTextSize(20);
            btnDown.setTextColor(0xFF4CAF50);
            btnDown.setPadding(12, 4, 12, 4);
            btnDown.setTag("down_" + i);
            btnDown.setEnabled(i < items.size() - 1);
            btnDown.setAlpha(i < items.size() - 1 ? 1.0f : 0.3f);
            row.addView(btnDown);

            views[i] = row;
            layout.addView(row);
        }
    }

    private void rebindReorderButtons(List<Fragment1ViewModel.PageItem> workingList,
                                       LinearLayout[] itemViews,
                                       LinearLayout layout,
                                       AlertDialog dialog) {
        // 重新绑定所有按钮的点击事件
        for (int i = 0; i < workingList.size(); i++) {
            final int index = i;
            TextView btnUp = itemViews[i].findViewWithTag("up_" + i);
            TextView btnDown = itemViews[i].findViewWithTag("down_" + i);
            if (btnUp != null) {
                btnUp.setOnClickListener(v -> {
                    if (index > 0) {
                        swapReorderItems(workingList, itemViews, index, index - 1);
                        refreshReorderList(layout, workingList, itemViews);
                        rebindReorderButtons(workingList, itemViews, layout, dialog);
                    }
                });
            }
            if (btnDown != null) {
                btnDown.setOnClickListener(v -> {
                    if (index < workingList.size() - 1) {
                        swapReorderItems(workingList, itemViews, index, index + 1);
                        refreshReorderList(layout, workingList, itemViews);
                        rebindReorderButtons(workingList, itemViews, layout, dialog);
                    }
                });
            }
        }
    }

    /** 根据标题查找页面当前位置 */
    private int findPagePosition(String title) {
        List<Fragment1ViewModel.PageItem> pages = viewModel.getPageList().getValue();
        if (pages == null) return -1;
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).getTitle().equals(title)) return i;
        }
        return -1;
    }

    @Override
    public void onResume() {
        super.onResume();
        // 每次回到首页都重新同步 Tab（新增/删除/修改规则或添加首页都会生效）
        String currentJson = loadRulesJson();
        lastRulesJson = currentJson;
        syncTabsWithRules();
    }

    // ==================== 规则 & Tab 同步逻辑 ====================

    /**
     * 根据当前爬虫规则同步首页 Tab，并自动爬取最新数据
     * - 新增规则：自动添加对应 Tab（无论是否有缓存数据）
     * - 删除规则：自动移除对应的 Tab
     * - 修改规则：旧 Tab 移除，新 Tab 添加
     * - 所有已启用的规则：自动执行爬虫获取最新数据
     */
    private void syncTabsWithRules() {
        // 1. 读取所有规则
        List<CrawlRule> rules = loadRules();
        if (rules == null) return;

        // 2. 收集有效目标 Tab 名 — 只对已启用的规则创建 Tab
        //    targetTab 为空时自动用规则名
        //    未启用的规则不占 Tab（防止"添加到首页"后所有规则同时出现）
        Set<String> validTabNames = new HashSet<>();
        for (CrawlRule r : rules) {
            if (!r.isEnabled()) continue;
            String tabName = r.getTargetTab();
            if (tabName == null || tabName.isEmpty()) {
                tabName = r.getName();
            }
            if (tabName != null && !tabName.isEmpty()) {
                validTabNames.add(tabName);
            }
        }

        // 3. 获取当前页面列表
        List<Fragment1ViewModel.PageItem> currentPages = viewModel.getPageList().getValue();

        // 4. 移除无效 Tab
        if (currentPages != null) {
            List<Integer> toRemove = new ArrayList<>();
            for (int i = 0; i < currentPages.size(); i++) {
                if (!validTabNames.contains(currentPages.get(i).getTitle())) {
                    toRemove.add(i);
                }
            }
            for (int i = toRemove.size() - 1; i >= 0; i--) {
                viewModel.removePage(toRemove.get(i));
            }
        }

        // 5. 获取剩余页面标题
        List<Fragment1ViewModel.PageItem> remaining = viewModel.getPageList().getValue();
        Set<String> existingTabs = new HashSet<>();
        if (remaining != null) {
            for (Fragment1ViewModel.PageItem p : remaining) {
                existingTabs.add(p.getTitle());
            }
        }

        // 6. 添加新 Tab
        for (String tabName : validTabNames) {
            if (!existingTabs.contains(tabName)) {
                viewModel.addPage(tabName, new ArrayList<>());
            }
        }

        // 7. 应用保存的自定义 Tab 顺序
        applySavedTabOrder();

        // 8. 自动爬取所有已启用的规则（搜索规则跳过）
        crawlAllEnabledRules(rules);
    }

    /**
     * 遍历所有规则，对已启用、选择器完整且非搜索模式的规则执行自动爬取
     * 搜索规则需要用户手动输入关键词，不自动爬取
     */
    private void crawlAllEnabledRules(List<CrawlRule> rules) {
        for (CrawlRule rule : rules) {
            // 搜索规则跳过自动爬取，需用户手动搜索
            if (rule.isSearchEnabled()) continue;
            if (rule.isEnabled() && isValidRule(rule)) {
                executeCrawl(rule);
            }
        }
    }

    /** 规则是否完整可用（必要的选择器不为空） */
    private boolean isValidRule(CrawlRule rule) {
        return rule.getUrl() != null && !rule.getUrl().isEmpty()
                && rule.getItemSelector() != null && !rule.getItemSelector().isEmpty()
                && rule.getTitleSelector() != null && !rule.getTitleSelector().isEmpty()
                && rule.getLinkSelector() != null && !rule.getLinkSelector().isEmpty();
    }

    /**
     * 对一条规则执行爬取，结果自动更新缓存和 ViewModel
     */
    private void executeCrawl(CrawlRule rule) {
        final String tabName = rule.getTargetTab() != null ? rule.getTargetTab() : rule.getName();

        // 构建详情页选择器 JSON
        String detailSelectorsJson = buildDetailSelectorsJson(rule);

        CrawlExecutor.execute(
                rule.getUrl(), rule.getSelectorType(),
                rule.getItemSelector(), rule.getTitleSelector(),
                rule.getLinkSelector(), rule.getImageSelector(),
                rule.getTimeSelector(), rule.getSummarySelector(),
                rule.getHeaders(), rule.isContentIsJson(),
                rule.getContentJsonArrayPath(),
                detailSelectorsJson,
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
                        // 直接更新 ViewModel（驱动 UI 刷新），不储存到本地
                        postResult(tabName, items);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        postError(rule.getName(), errorMessage);
                    }

                    private void postResult(String name, List<NewsItem> items) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            viewModel.mergePageDataByTitle(name, items);
                        });
                    }

                    private void postError(String ruleName, String msg) {
                        if (getActivity() == null) return;
                        android.util.Log.e("CrawlAuto", ruleName + " 刷新失败: " + msg);
                        AppLogger.e("CrawlAuto", ruleName + " 刷新失败: " + msg);
                        getActivity().runOnUiThread(() -> {
                            Toast.makeText(getContext(),
                                    ruleName + " 刷新失败: " + msg,
                                    Toast.LENGTH_SHORT).show();
                        });
                    }
                }
        );
    }

    /** 从 SharedPreferences 读取规则列表的 JSON（用于比对是否修改） */
    private String loadRulesJson() {
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(RULES_PREFS, Context.MODE_PRIVATE);
        return prefs.getString(RULES_KEY, "[]");
    }

    /** 从 SharedPreferences 读取规则列表 */
    private List<CrawlRule> loadRules() {
        String json = loadRulesJson();
        List<CrawlRule> rules = gson.fromJson(json,
                new TypeToken<List<CrawlRule>>(){}.getType());
        return rules != null ? rules : new ArrayList<>();
    }

    public Fragment1ViewModel getViewModel() {
        return viewModel;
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
        // 选择器类型（仅当已有详情字段时才添加，避免空配置干扰 openUrl 的判断）
        if (hasContent && rule.getSelectorType() != null) {
            sb.append(",\"selectorType\":\"").append(escapeJson(rule.getSelectorType())).append("\"");
        }

        // 详情页独立选择器类型（如有单独设置）
        if (hasContent && rule.getDetailSelectorType() != null && !rule.getDetailSelectorType().isEmpty()) {
            sb.append(",\"detailSelectorType\":\"").append(escapeJson(rule.getDetailSelectorType())).append("\"");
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
        if (hasContent && rule.getDetailFilterSelectors() != null && !rule.getDetailFilterSelectors().isEmpty()) {
            sb.append(",\"filterSelectors\":\"").append(escapeJson(rule.getDetailFilterSelectors())).append("\"");
        }

        sb.append("}");
        return hasContent ? sb.toString() : null;
    }

    // ==================== Tab 排序持久化 ====================

    /**
     * 将当前 Tab 顺序保存到 SharedPreferences
     */
    private void saveTabOrder(List<Fragment1ViewModel.PageItem> pages) {
        List<String> titles = new ArrayList<>();
        for (Fragment1ViewModel.PageItem p : pages) {
            titles.add(p.getTitle());
        }
        String json = gson.toJson(titles);
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(RULES_PREFS, Context.MODE_PRIVATE);
        prefs.edit().putString(TAB_ORDER_KEY, json).apply();
    }

    /**
     * 从 SharedPreferences 读取保存的 Tab 顺序
     */
    private List<String> loadTabOrder() {
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(RULES_PREFS, Context.MODE_PRIVATE);
        String json = prefs.getString(TAB_ORDER_KEY, null);
        if (json == null) return null;
        return gson.fromJson(json, new TypeToken<List<String>>(){}.getType());
    }

    /**
     * 根据保存的 Tab 顺序重新排列 ViewModel 中的页面
     */
    private void applySavedTabOrder() {
        List<String> savedOrder = loadTabOrder();
        if (savedOrder == null || savedOrder.isEmpty()) return;

        List<Fragment1ViewModel.PageItem> currentPages = viewModel.getPageList().getValue();
        if (currentPages == null || currentPages.isEmpty()) return;

        // 按保存的顺序重新排列
        List<Fragment1ViewModel.PageItem> reordered = new ArrayList<>();
        // 先按保存顺序添加存在的页面
        for (String title : savedOrder) {
            for (Fragment1ViewModel.PageItem page : currentPages) {
                if (page.getTitle().equals(title)) {
                    reordered.add(page);
                    break;
                }
            }
        }
        // 补充保存顺序中不存在的页面（新添加的规则产生的 Tab）
        for (Fragment1ViewModel.PageItem page : currentPages) {
            if (!reordered.contains(page)) {
                reordered.add(page);
            }
        }

        // 只有当顺序确实有变化时才更新
        boolean changed = false;
        if (reordered.size() == currentPages.size()) {
            for (int i = 0; i < currentPages.size(); i++) {
                if (!currentPages.get(i).getTitle().equals(reordered.get(i).getTitle())) {
                    changed = true;
                    break;
                }
            }
        } else {
            changed = true;
        }

        if (changed) {
            List<Fragment1ViewModel.PageItem> list = viewModel.getPageList().getValue();
            if (list != null) {
                list.clear();
                list.addAll(reordered);
                viewModel.replaceAllPages(list);
            }
        }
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
