package com.mymeiri.rule;

import android.app.Dialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.mymeiri.R;
import com.mymeiri.rule.executor.CrawlExecutor;
import com.mymeiri.ui.fragment1.NewsItem;

import java.util.List;

/**
 * 编辑/新建爬虫规则弹窗 - BottomSheetDialogFragment
 * 从底部滑出的全屏弹窗，提供完整的规则编辑表单
 * 支持：CSS / XPath / JSON 选择器类型切换、选择器帮助示例、调试运行、保存/取消
 */
public class EditRuleDialog extends BottomSheetDialogFragment {

    /** 保存规则的回调接口 */
    public interface OnSaveListener {
        void onSave(CrawlRule rule);
    }

    /** 正在编辑的已有规则（null 表示新建模式） */
    private CrawlRule existingRule;
    /** 保存回调 */
    private OnSaveListener listener;
    /** 当前选择器类型："css" / "xpath" / "json" */
    private String currentSelectorType = "css";
    /** 详情页选择器类型："css" / "xpath" / "json" */
    private String currentDetailSelectorType = "css";

    // ========== UI 控件（保存/调试方法需要访问） ==========
    private CheckBox cbContentIsJson, cbSearchMode, cbExtractMode, cbWbiSign;
    private CheckBox cbPagination, cbDetailExtract;
    private EditText etRequestDelay, etMaxResults, etUserAgents;
    private EditText etPaginationParam, etPaginationMax, etExtendsRule;
    private EditText etSearchParamName, etExtractStart, etExtractEnd;
    private EditText etDetailExtractStart, etDetailExtractEnd;
    private EditText etDetailFilterSelectors;

    /**
     * 创建 EditRuleDialog 实例
     * @param rule 已有规则对象（编辑模式）或 null（新建模式）
     * @param listener 保存回调
     */
    public static EditRuleDialog newInstance(CrawlRule rule, OnSaveListener listener) {
        EditRuleDialog dialog = new EditRuleDialog();
        dialog.existingRule = rule;
        dialog.listener = listener;
        return dialog;
    }

    /** 创建 Dialog：展开 BottomSheet 到全屏，避免收起 */
    @NonNull
    @Override
    public BottomSheetDialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            View bottomSheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                bottomSheet.setNestedScrollingEnabled(true);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.dialog_edit_rule, container, false);

        EditText etName = view.findViewById(R.id.et_rule_name);
        EditText etUrl = view.findViewById(R.id.et_rule_url);
        EditText etItemSelector = view.findViewById(R.id.et_item_selector);
        EditText etTitleSelector = view.findViewById(R.id.et_title_selector);
        EditText etLinkSelector = view.findViewById(R.id.et_link_selector);
        EditText etImageSelector = view.findViewById(R.id.et_image_selector);
        EditText etTimeSelector = view.findViewById(R.id.et_time_selector);
        EditText etSummarySelector = view.findViewById(R.id.et_summary_selector);
        EditText etTargetTab = view.findViewById(R.id.et_target_tab);
        EditText etHeaders = view.findViewById(R.id.et_headers);
        EditText etDetailContent = view.findViewById(R.id.et_detail_content_selector);
        EditText etDetailTitle = view.findViewById(R.id.et_detail_title_selector);
        EditText etDetailTime = view.findViewById(R.id.et_detail_time_selector);
        EditText etDetailImage = view.findViewById(R.id.et_detail_image_selector);
        EditText etDetailVideo = view.findViewById(R.id.et_detail_video_selector);
        etDetailFilterSelectors = view.findViewById(R.id.et_detail_filter_selectors);
        RadioButton rbDetailCss = view.findViewById(R.id.rb_detail_css);
        RadioButton rbDetailXpath = view.findViewById(R.id.rb_detail_xpath);
        RadioButton rbDetailJson = view.findViewById(R.id.rb_detail_json);
        View layoutDetailSelectorType = view.findViewById(R.id.layout_detail_selector_type);
        etRequestDelay = view.findViewById(R.id.et_request_delay);
        etMaxResults = view.findViewById(R.id.et_max_results);

        // 详情页字符串截取
        cbDetailExtract = view.findViewById(R.id.cb_detail_extract);
        View layoutDetailExtractDelimiters = view.findViewById(R.id.layout_detail_extract_delimiters);
        etDetailExtractStart = view.findViewById(R.id.et_detail_extract_start);
        etDetailExtractEnd = view.findViewById(R.id.et_detail_extract_end);

        RadioButton rbCss = view.findViewById(R.id.rb_css);
        RadioButton rbXpath = view.findViewById(R.id.rb_xpath);
        RadioButton rbJson = view.findViewById(R.id.rb_json);
        cbContentIsJson = view.findViewById(R.id.cb_content_is_json);
        View layoutJsonArrayPath = view.findViewById(R.id.layout_json_array_path);
        EditText etJsonArrayPath = view.findViewById(R.id.et_json_array_path);
        TextView tvHelpTitle = view.findViewById(R.id.tv_help_title);
        TextView tvHelpContent = view.findViewById(R.id.tv_help_content);
        tvHelpTitle.setOnClickListener(v -> {
            boolean visible = tvHelpContent.getVisibility() == View.VISIBLE;
            tvHelpContent.setVisibility(visible ? View.GONE : View.VISIBLE);
        });
        Button btnDebug = view.findViewById(R.id.btn_debug_selector);
        Button btnSave = view.findViewById(R.id.btn_save_rule);
        Button btnCancel = view.findViewById(R.id.btn_cancel_rule);

        // ========== 搜索模式 ==========
        cbSearchMode = view.findViewById(R.id.cb_search_mode);
        View layoutSearchParam = view.findViewById(R.id.layout_search_param);
        etSearchParamName = view.findViewById(R.id.et_search_param_name);

        // ========== 字符串截取模式 ==========
        cbExtractMode = view.findViewById(R.id.cb_extract_mode);
        View layoutExtractDelimiters = view.findViewById(R.id.layout_extract_delimiters);
        View layoutExtractHint = view.findViewById(R.id.layout_extract_hint);
        etExtractStart = view.findViewById(R.id.et_extract_start);
        etExtractEnd = view.findViewById(R.id.et_extract_end);

        // ========== WBI 签名 ==========
        cbWbiSign = view.findViewById(R.id.cb_wbi_sign);

        // ========== User-Agent 池 ==========
        etUserAgents = view.findViewById(R.id.et_user_agents);

        // ========== 分页遍历 ==========
        cbPagination = view.findViewById(R.id.cb_pagination);
        View layoutPaginationConfig = view.findViewById(R.id.layout_pagination_config);
        etPaginationParam = view.findViewById(R.id.et_pagination_param);
        etPaginationMax = view.findViewById(R.id.et_pagination_max);

        // ========== 规则继承 ==========
        etExtendsRule = view.findViewById(R.id.et_extends_rule);
        Button btnSelectParentRule = view.findViewById(R.id.btn_select_parent_rule);

        // ========== 详情页字符串截取复选框切换 ==========
        cbDetailExtract.setOnCheckedChangeListener((buttonView, isChecked) -> {
            int vis = isChecked ? View.VISIBLE : View.GONE;
            layoutDetailExtractDelimiters.setVisibility(vis);
        });

        // 初始状态
        rbCss.setChecked(true);
        rbXpath.setChecked(false);
        rbJson.setChecked(false);
        cbContentIsJson.setVisibility(View.VISIBLE);
        cbContentIsJson.setChecked(false);
        layoutJsonArrayPath.setVisibility(View.GONE);
        updateHelpContent("css", false, tvHelpTitle, tvHelpContent);
        updateHints("css", false, etItemSelector, etTitleSelector, etLinkSelector,
                etImageSelector, etTimeSelector, etSummarySelector);

        // 选择器类型切换
        View.OnClickListener selectorListener = v -> {
            int id = v.getId();
            rbCss.setChecked(id == R.id.rb_css);
            rbXpath.setChecked(id == R.id.rb_xpath);
            rbJson.setChecked(id == R.id.rb_json);

            if (id == R.id.rb_css) {
                currentSelectorType = "css";
                cbContentIsJson.setVisibility(View.VISIBLE);
                boolean isJsonChecked = cbContentIsJson.isChecked();
                layoutJsonArrayPath.setVisibility(isJsonChecked ? View.VISIBLE : View.GONE);
                updateHints("css", isJsonChecked, etItemSelector, etTitleSelector, etLinkSelector,
                        etImageSelector, etTimeSelector, etSummarySelector);
                updateHelpContent("css", isJsonChecked, tvHelpTitle, tvHelpContent);
            } else if (id == R.id.rb_xpath) {
                currentSelectorType = "xpath";
                cbContentIsJson.setVisibility(View.GONE);
                cbContentIsJson.setChecked(false);
                layoutJsonArrayPath.setVisibility(View.GONE);
                updateHints("xpath", false, etItemSelector, etTitleSelector, etLinkSelector,
                        etImageSelector, etTimeSelector, etSummarySelector);
                updateHelpContent("xpath", false, tvHelpTitle, tvHelpContent);
            } else {
                currentSelectorType = "json";
                cbContentIsJson.setVisibility(View.GONE);
                cbContentIsJson.setChecked(false);
                layoutJsonArrayPath.setVisibility(View.GONE);
                updateHints("json", false, etItemSelector, etTitleSelector, etLinkSelector,
                        etImageSelector, etTimeSelector, etSummarySelector);
                updateHelpContent("json", false, tvHelpTitle, tvHelpContent);
            }
        };
        rbCss.setOnClickListener(selectorListener);
        rbXpath.setOnClickListener(selectorListener);
        rbJson.setOnClickListener(selectorListener);

        // 详情页选择器类型切换
        View.OnClickListener detailSelectorListener = v -> {
            int id = v.getId();
            rbDetailCss.setChecked(id == R.id.rb_detail_css);
            rbDetailXpath.setChecked(id == R.id.rb_detail_xpath);
            rbDetailJson.setChecked(id == R.id.rb_detail_json);

            if (id == R.id.rb_detail_css) {
                currentDetailSelectorType = "css";
            } else if (id == R.id.rb_detail_xpath) {
                currentDetailSelectorType = "xpath";
            } else {
                currentDetailSelectorType = "json";
            }
        };
        rbDetailCss.setOnClickListener(detailSelectorListener);
        rbDetailXpath.setOnClickListener(detailSelectorListener);
        rbDetailJson.setOnClickListener(detailSelectorListener);

        // 内容为JSON复选框切换：CSS模式下切换帮助、提示和数组路径输入
        cbContentIsJson.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if ("css".equals(currentSelectorType)) {
                layoutJsonArrayPath.setVisibility(isChecked ? View.VISIBLE : View.GONE);
                updateHints("css", isChecked, etItemSelector, etTitleSelector, etLinkSelector,
                        etImageSelector, etTimeSelector, etSummarySelector);
                updateHelpContent("css", isChecked, tvHelpTitle, tvHelpContent);
            }
        });

        // ========== 搜索模式复选框切换 ==========
        cbSearchMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            layoutSearchParam.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            if (isChecked && etSearchParamName.getText().toString().trim().isEmpty()) {
                etSearchParamName.setText("keyword");
            }
        });

        // URL 输入自动检测：如果 URL 以 ?xxx= 或 &xxx= 结尾，自动提示启用搜索模式
        TextWatcher urlSearchWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String url = s.toString().trim();
                // 检测 ?xxx= 或 &xxx= 结尾的模式
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&](\\w+)=\\s*$").matcher(url);
                if (m.find()) {
                    String paramName = m.group(1);
                    if (!cbSearchMode.isChecked()) {
                        cbSearchMode.setChecked(true);
                    }
                    etSearchParamName.setText(paramName);
                }
            }
        };
        etUrl.addTextChangedListener(urlSearchWatcher);

        // ========== 字符串截取复选框切换 ==========
        cbExtractMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            int extractVis = isChecked ? View.VISIBLE : View.GONE;
            layoutExtractDelimiters.setVisibility(extractVis);
            layoutExtractHint.setVisibility(extractVis);
            // 不强制切换选择器类型——截取后的内容格式由选择器类型决定
            // CSS → 截取内容当作 HTML 解析；XPath → 当作 XML 解析；JSON → 当作 JSON 解析
        });

        // ========== 分页复选框切换 ==========
        cbPagination.setOnCheckedChangeListener((buttonView, isChecked) -> {
            layoutPaginationConfig.setVisibility(isChecked ? View.VISIBLE : View.GONE);
        });

        // ========== 父规则选择按钮 ==========
        btnSelectParentRule.setOnClickListener(v -> {
            // 通过 getParentFragment 或 activity 获取规则列表
            if (getActivity() == null) return;
            RuleViewModel vm = new androidx.lifecycle.ViewModelProvider(getActivity()).get(RuleViewModel.class);
            java.util.List<CrawlRule> allRules = vm.getAllRules().getValue();
            if (allRules == null || allRules.isEmpty()) {
                Toast.makeText(getContext(), "暂无可用规则", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] names = new String[allRules.size()];
            for (int i = 0; i < allRules.size(); i++) {
                names[i] = allRules.get(i).getName();
            }
            new AlertDialog.Builder(requireContext())
                    .setTitle("选择父规则")
                    .setItems(names, (dialog, which) -> {
                        etExtendsRule.setText(names[which]);
                    })
                    .setNegativeButton("取消", null)
                    .show();
        });

        // 编辑模式预填数据
        if (existingRule != null) {
            etName.setText(existingRule.getName());
            etUrl.setText(existingRule.getUrl());
            etItemSelector.setText(existingRule.getItemSelector());
            etTitleSelector.setText(existingRule.getTitleSelector());
            etLinkSelector.setText(existingRule.getLinkSelector());
            etImageSelector.setText(existingRule.getImageSelector());
            etTimeSelector.setText(existingRule.getTimeSelector());
            etSummarySelector.setText(existingRule.getSummarySelector());
            etTargetTab.setText(existingRule.getTargetTab());
            if (existingRule.getHeaders() != null) {
                etHeaders.setText(existingRule.getHeaders());
            }
            // 详情页选择器预填
            if (existingRule.getDetailContentSelector() != null)
                etDetailContent.setText(existingRule.getDetailContentSelector());
            if (existingRule.getDetailTitleSelector() != null)
                etDetailTitle.setText(existingRule.getDetailTitleSelector());
            if (existingRule.getDetailTimeSelector() != null)
                etDetailTime.setText(existingRule.getDetailTimeSelector());
            if (existingRule.getDetailImageSelector() != null)
                etDetailImage.setText(existingRule.getDetailImageSelector());
            if (existingRule.getDetailVideoSelector() != null)
                etDetailVideo.setText(existingRule.getDetailVideoSelector());
            if (existingRule.getDetailFilterSelectors() != null)
                etDetailFilterSelectors.setText(existingRule.getDetailFilterSelectors());

            // 详情页选择器类型预填
            String detailType = existingRule.getDetailSelectorType();
            if (detailType == null) {
                detailType = existingRule.getSelectorType();
            }
            if ("xpath".equals(detailType)) {
                rbDetailXpath.setChecked(true);
                rbDetailCss.setChecked(false);
                rbDetailJson.setChecked(false);
                currentDetailSelectorType = "xpath";
            } else if ("json".equals(detailType)) {
                rbDetailJson.setChecked(true);
                rbDetailCss.setChecked(false);
                rbDetailXpath.setChecked(false);
                currentDetailSelectorType = "json";
            } else {
                rbDetailCss.setChecked(true);
                rbDetailXpath.setChecked(false);
                rbDetailJson.setChecked(false);
                currentDetailSelectorType = "css";
            }

            // 详情页字符串截取预填
            if (existingRule.isDetailExtractEnabled()) {
                cbDetailExtract.setChecked(true);
                layoutDetailExtractDelimiters.setVisibility(View.VISIBLE);
                if (existingRule.getDetailExtractStartDelimiter() != null)
                    etDetailExtractStart.setText(existingRule.getDetailExtractStartDelimiter());
                if (existingRule.getDetailExtractEndDelimiter() != null)
                    etDetailExtractEnd.setText(existingRule.getDetailExtractEndDelimiter());
            } else {
                cbDetailExtract.setChecked(false);
                layoutDetailExtractDelimiters.setVisibility(View.GONE);
            }

            // 搜索模式预填
            if (existingRule.isSearchEnabled()) {
                cbSearchMode.setChecked(true);
                layoutSearchParam.setVisibility(View.VISIBLE);
                if (existingRule.getSearchParamName() != null) {
                    etSearchParamName.setText(existingRule.getSearchParamName());
                }
            } else {
                cbSearchMode.setChecked(false);
                layoutSearchParam.setVisibility(View.GONE);
            }

            // 字符串截取模式预填
            if (existingRule.isExtractEnabled()) {
                cbExtractMode.setChecked(true);
                layoutExtractDelimiters.setVisibility(View.VISIBLE);
                layoutExtractHint.setVisibility(View.VISIBLE);
                if (existingRule.getExtractStartDelimiter() != null)
                    etExtractStart.setText(existingRule.getExtractStartDelimiter());
                if (existingRule.getExtractEndDelimiter() != null)
                    etExtractEnd.setText(existingRule.getExtractEndDelimiter());
                // 不强制切换选择器类型——由 selectorType 字段决定
            } else {
                cbExtractMode.setChecked(false);
                layoutExtractDelimiters.setVisibility(View.GONE);
                layoutExtractHint.setVisibility(View.GONE);
            }

            // WBI 签名预填
            cbWbiSign.setChecked(existingRule.isWbiSignEnabled());

            // 请求间隔 / 最大结果数预填
            if (existingRule.getRequestDelay() > 0) {
                etRequestDelay.setText(String.valueOf(existingRule.getRequestDelay()));
            }
            if (existingRule.getMaxResults() > 0) {
                etMaxResults.setText(String.valueOf(existingRule.getMaxResults()));
            }

            // UA 池预填
            if (existingRule.getUserAgents() != null) {
                etUserAgents.setText(existingRule.getUserAgents());
            }

            // 分页预填
            if (existingRule.isPaginationEnabled()) {
                cbPagination.setChecked(true);
                layoutPaginationConfig.setVisibility(View.VISIBLE);
                if (existingRule.getPaginationParamName() != null) {
                    etPaginationParam.setText(existingRule.getPaginationParamName());
                }
                if (existingRule.getPaginationMaxPages() > 0) {
                    etPaginationMax.setText(String.valueOf(existingRule.getPaginationMaxPages()));
                }
            } else {
                cbPagination.setChecked(false);
                layoutPaginationConfig.setVisibility(View.GONE);
            }

            // 规则继承预填
            if (existingRule.getExtendsRuleName() != null) {
                etExtendsRule.setText(existingRule.getExtendsRuleName());
            }

            // 继承字段视觉提示：子规则中空字段显示父规则的值
            if (existingRule.getExtendsRuleName() != null && getActivity() != null) {
                RuleViewModel parentVm = new androidx.lifecycle.ViewModelProvider(getActivity()).get(RuleViewModel.class);
                java.util.List<CrawlRule> allRules = parentVm.getAllRules().getValue();
                if (allRules != null) {
                    for (CrawlRule parent : allRules) {
                        if (existingRule.getExtendsRuleName().equals(parent.getName())) {
                            setInheritedHint(etUrl, existingRule.getUrl(), parent.getUrl());
                            setInheritedHint(etItemSelector, existingRule.getItemSelector(), parent.getItemSelector());
                            setInheritedHint(etTitleSelector, existingRule.getTitleSelector(), parent.getTitleSelector());
                            setInheritedHint(etLinkSelector, existingRule.getLinkSelector(), parent.getLinkSelector());
                            setInheritedHint(etImageSelector, existingRule.getImageSelector(), parent.getImageSelector());
                            setInheritedHint(etTimeSelector, existingRule.getTimeSelector(), parent.getTimeSelector());
                            setInheritedHint(etSummarySelector, existingRule.getSummarySelector(), parent.getSummarySelector());
                            setInheritedHint(etHeaders, existingRule.getHeaders(), parent.getHeaders());
                            setInheritedHint(etUserAgents, existingRule.getUserAgents(), parent.getUserAgents());
                            setInheritedHint(etPaginationParam, existingRule.getPaginationParamName(), parent.getPaginationParamName());
                            setInheritedHint(etDetailContent, existingRule.getDetailContentSelector(), parent.getDetailContentSelector());
                            setInheritedHint(etDetailTitle, existingRule.getDetailTitleSelector(), parent.getDetailTitleSelector());
                            setInheritedHint(etDetailTime, existingRule.getDetailTimeSelector(), parent.getDetailTimeSelector());
                            setInheritedHint(etDetailImage, existingRule.getDetailImageSelector(), parent.getDetailImageSelector());
                            setInheritedHint(etDetailVideo, existingRule.getDetailVideoSelector(), parent.getDetailVideoSelector());
                            break;
                        }
                    }
                }
            }

            String st = existingRule.getSelectorType();
            if ("json".equals(st)) {
                rbJson.setChecked(true);
                rbCss.setChecked(false);
                rbXpath.setChecked(false);
                cbContentIsJson.setVisibility(View.GONE);
                cbContentIsJson.setChecked(false);
                currentSelectorType = "json";
                updateHelpContent("json", false, tvHelpTitle, tvHelpContent);
                updateHints("json", false, etItemSelector, etTitleSelector, etLinkSelector,
                        etImageSelector, etTimeSelector, etSummarySelector);
            } else if ("xpath".equals(st)) {
                rbXpath.setChecked(true);
                rbCss.setChecked(false);
                rbJson.setChecked(false);
                cbContentIsJson.setVisibility(View.GONE);
                cbContentIsJson.setChecked(false);
                currentSelectorType = "xpath";
                updateHelpContent("xpath", false, tvHelpTitle, tvHelpContent);
                updateHints("xpath", false, etItemSelector, etTitleSelector, etLinkSelector,
                        etImageSelector, etTimeSelector, etSummarySelector);
            } else {
                rbCss.setChecked(true);
                rbXpath.setChecked(false);
                rbJson.setChecked(false);
                cbContentIsJson.setVisibility(View.VISIBLE);
                boolean isJsonContent = existingRule.isContentIsJson();
                cbContentIsJson.setChecked(isJsonContent);
                if (isJsonContent && existingRule.getContentJsonArrayPath() != null) {
                    etJsonArrayPath.setText(existingRule.getContentJsonArrayPath());
                    layoutJsonArrayPath.setVisibility(View.VISIBLE);
                } else {
                    layoutJsonArrayPath.setVisibility(View.GONE);
                }
                currentSelectorType = "css";
                updateHelpContent("css", isJsonContent, tvHelpTitle, tvHelpContent);
                updateHints("css", isJsonContent, etItemSelector, etTitleSelector, etLinkSelector,
                        etImageSelector, etTimeSelector, etSummarySelector);
            }
        }

        // 新建规则时预填默认 User-Agent
        if (existingRule == null && etHeaders.getText().toString().isEmpty()) {
            etHeaders.setText("{\"User-Agent\":\"Mozilla/5.0 (Linux; Android 13; V2073A Build/TP1A.220624.014) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/101.0.4951.74 Mobile Safari/537.36\"}");
        }

        // 调试按钮 - 完整爬取并展示结果
        btnDebug.setOnClickListener(v -> {
            String url = etUrl.getText().toString().trim();
            String itemSelector = etItemSelector.getText().toString().trim();
            String titleSelector = etTitleSelector.getText().toString().trim();
            String linkSelector = etLinkSelector.getText().toString().trim();
            String imageSelector = etImageSelector.getText().toString().trim();
            String timeSelector = etTimeSelector.getText().toString().trim();
            String summarySelector = etSummarySelector.getText().toString().trim();
            String headersJson = etHeaders.getText().toString().trim();
            String jsonArrayPath = etJsonArrayPath.getText().toString().trim();

            if (url.isEmpty() || itemSelector.isEmpty() || titleSelector.isEmpty() || linkSelector.isEmpty()) {
                Toast.makeText(getContext(),
                        R.string.rule_fields_required, Toast.LENGTH_SHORT).show();
                return;
            }

            // 选择器语法校验
            String validationMsg = validateSelectors(currentSelectorType,
                    itemSelector, titleSelector, linkSelector,
                    imageSelector, timeSelector, summarySelector);
            if (validationMsg != null) {
                new AlertDialog.Builder(requireContext())
                        .setTitle("选择器语法警告")
                        .setMessage(validationMsg)
                        .setPositiveButton("忽略并继续", (d,w) -> doDebug(url, itemSelector, titleSelector,
                                linkSelector, imageSelector, timeSelector, summarySelector,
                                headersJson, jsonArrayPath))
                        .setNegativeButton("返回修改", null)
                        .show();
                return;
            }

            doDebug(url, itemSelector, titleSelector,
                    linkSelector, imageSelector, timeSelector, summarySelector,
                    headersJson, jsonArrayPath);
        });

        // 详情页调试按钮
        Button btnDebugDetail = view.findViewById(R.id.btn_debug_detail);
        EditText etDebugDetailUrl = view.findViewById(R.id.et_debug_detail_url);
        btnDebugDetail.setOnClickListener(v -> {
            String testUrl = etDebugDetailUrl.getText().toString().trim();
            if (testUrl.isEmpty()) {
                Toast.makeText(getContext(), "请先输入要调试的详情页 URL", Toast.LENGTH_SHORT).show();
                return;
            }

            // 读取当前详情页配置
            String detailVideo = etDetailVideo.getText().toString().trim();
            String detailContent = etDetailContent.getText().toString().trim();
            String detailTitle = etDetailTitle.getText().toString().trim();
            String detailTime = etDetailTime.getText().toString().trim();
            String detailImage = etDetailImage.getText().toString().trim();
            String headersJson = etHeaders.getText().toString().trim();
            boolean detailExtract = cbDetailExtract.isChecked();
            String extractStart = detailExtract ? etDetailExtractStart.getText().toString().trim() : "";
            String extractEnd = detailExtract ? etDetailExtractEnd.getText().toString().trim() : "";
            EditText etDetailFilter = view.findViewById(R.id.et_detail_filter_selectors);
            String filterSelectors = etDetailFilter.getText().toString().trim();

            Toast.makeText(getContext(), "正在调试详情页…", Toast.LENGTH_SHORT).show();

            // 优先测试视频提取
            if (!detailVideo.isEmpty()) {
                debugDetailVideo(testUrl, detailVideo, currentDetailSelectorType,
                        headersJson, detailExtract, extractStart, extractEnd);
            } else if (!detailContent.isEmpty()) {
                debugDetailContent(testUrl, detailContent, detailTitle, detailTime, detailImage,
                        currentDetailSelectorType, headersJson, detailExtract, extractStart, extractEnd,
                        filterSelectors);
            } else {
                // 没有配任何选择器，显示提示
                showDebugDetailResult("未配置任何详情页选择器", null);
            }
        });

        // 保存按钮
        btnSave.setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String url = etUrl.getText().toString().trim();
            String itemSelector = etItemSelector.getText().toString().trim();
            String titleSelector = etTitleSelector.getText().toString().trim();
            String linkSelector = etLinkSelector.getText().toString().trim();
            String imageSelector = etImageSelector.getText().toString().trim();
            String timeSelector = etTimeSelector.getText().toString().trim();
            String summarySelector = etSummarySelector.getText().toString().trim();
            String targetTab = etTargetTab.getText().toString().trim();
            String headersJson = etHeaders.getText().toString().trim();
            String jsonArrayPath = etJsonArrayPath.getText().toString().trim();
            String detailContent = etDetailContent.getText().toString().trim();
            String detailTitle = etDetailTitle.getText().toString().trim();
            String detailTime = etDetailTime.getText().toString().trim();
            String detailImage = etDetailImage.getText().toString().trim();
            String detailVideo = etDetailVideo.getText().toString().trim();

            if (name.isEmpty() || url.isEmpty() || itemSelector.isEmpty()
                    || titleSelector.isEmpty() || linkSelector.isEmpty()) {
                Toast.makeText(getContext(), R.string.rule_fields_required, Toast.LENGTH_SHORT).show();
                return;
            }

            // 选择器语法校验
            String valMsg = validateSelectors(currentSelectorType,
                    itemSelector, titleSelector, linkSelector,
                    imageSelector, timeSelector, summarySelector);
            if (valMsg != null) {
                new AlertDialog.Builder(requireContext())
                        .setTitle("选择器语法警告")
                        .setMessage(valMsg)
                        .setPositiveButton("忽略并保存", (d,w) -> doSave(name, url, itemSelector,
                                titleSelector, linkSelector, imageSelector, timeSelector,
                                summarySelector, targetTab, headersJson, jsonArrayPath,
                                detailContent, detailTitle, detailTime, detailImage, detailVideo))
                        .setNegativeButton("返回修改", null)
                        .show();
                return;
            }

            doSave(name, url, itemSelector, titleSelector, linkSelector, imageSelector,
                    timeSelector, summarySelector, targetTab, headersJson, jsonArrayPath,
                    detailContent, detailTitle, detailTime, detailImage, detailVideo);
            dismiss();
        });

        btnCancel.setOnClickListener(v -> dismiss());

        // ========== TabLayout 切换 ==========
        com.google.android.material.tabs.TabLayout tabLayout = view.findViewById(R.id.tab_rule_editor);
        View tabListContent = view.findViewById(R.id.tab_list_content);
        View tabDetailContent = view.findViewById(R.id.tab_detail_content);
        tabLayout.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab) {
                tabListContent.setVisibility(tab.getPosition() == 0 ? View.VISIBLE : View.GONE);
                tabDetailContent.setVisibility(tab.getPosition() == 1 ? View.VISIBLE : View.GONE);
            }
            @Override
            public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab) {}
            @Override
            public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab) {}
        });



        // 详情页配置帮助按钮
        TextView btnDetailHelp = view.findViewById(R.id.btn_detail_help);
        btnDetailHelp.setOnClickListener(v -> showDetailHelpDialog());

        return view;
    }

    /** 启动时强制展开 BottomSheet */
    @Override
    public void onStart() {
        super.onStart();
        BottomSheetDialog dialog = (BottomSheetDialog) getDialog();
        if (dialog != null) {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        }
    }

    /** 弹出详情页配置帮助弹窗 */
    private void showDetailHelpDialog() {
        if (getContext() == null) return;
        new AlertDialog.Builder(requireContext())
                .setTitle("📖 详情页规则说明")
                .setMessage(
                        "配置详情页选择器后，点击新闻条目时按规则提取内容。\n\n" +
                        "━━━ 正文提取 ━━━\n" +
                        "• 正文选择器：提取文章正文 HTML\n" +
                        "• 标题/时间/图片：可选，提取对应信息\n" +
                        "• 不写 @@attr 时自动回退：\n" +
                        "  src → data-src → data-original → …\n" +
                        "• 不配正文选择器时自动检测正文\n\n" +
                        "━━━ 视频提取 ━━━\n" +
                        "• 视频选择器：提取视频播放地址\n" +
                        "• 提取成功 → 播放器播放\n" +
                        "• 提取失败 → 自动降级阅读模式\n" +
                        "• 不写 @@attr 自动回退：\n" +
                        "  src → href → data-src → data-url → text()\n\n" +
                        "━━━ @@text() ━━━\n" +
                        "• 取元素的纯文本内容\n" +
                        "• 常见用途：取 script 标签里的数据\n" +
                        "• 写法：script@@text()\n" +
                        "• 常配合 @@between 一起用\n\n" +
                        "━━━ @@between(前缀,后缀) ━━━\n" +
                        "• 在取到的文本中截取两个标记之间的内容\n" +
                        "• 所有选择器字段都支持（正文、视频等）\n" +
                        "• prefix/suffix 含逗号时用 \\, 转义\n" +
                        "• 不需要勾选字符串截取\n\n" +
                        "━━━ 正文和视频独立配置 ━━━\n" +
                        "正文和视频不冲突，可以各自用不同方式：\n" +
                        "• 正文用 CSS 取页面元素\n" +
                        "• 视频用 @@text()@@between() 从脚本截取\n" +
                        "• 两者互不影响，不需要切模式\n\n" +
                        "━━━ 常见写法 ━━━\n" +
                        "video │ video 标签任何属性\n" +
                        "video@@src │ 强制取 src\n" +
                        "iframe@@src │ iframe 嵌入视频\n" +
                        "div@@data-video │ 自定义属性\n" +
                        "script@@text() │ 取脚本内容\n" +
                        "script@@text()@@between(mobileUrl\":\",\")\n" +
                        "  │ 从脚本里截取 mobileUrl 的值\n" +
                        ".//video/@src │ XPath\n\n" +
                        "💡 提示：正文用CSS、视频从脚本截取时，\n" +
                        "选择器类型保持 CSS 即可，视频选择器里\n" +
                        "直接用 @@text()@@between()")
                .setPositiveButton("知道了", null)
                .show();
    }

    /** 打开媒体播放器（测试视频地址） */
    private void openVideoPlayer(String url, String title) {
        if (getActivity() == null) return;
        android.content.Intent intent = new android.content.Intent(getActivity(),
                com.mymeiri.AudioPlayerActivity.class);
        intent.putExtra("audio_url", url);
        intent.putExtra("audio_title", title);
        getActivity().startActivity(intent);
    }

    /** 调试详情页视频提取 */
    private void debugDetailVideo(String testUrl, String videoSelector, String selectorType,
                                   String headersJson, boolean extractEnabled,
                                   String extractStart, String extractEnd) {
        CrawlExecutor.extractField(testUrl, selectorType, videoSelector,
                headersJson.isEmpty() ? null : headersJson,
                extractEnabled,
                extractEnabled ? extractStart : null,
                extractEnabled ? extractEnd : null,
                new CrawlExecutor.OnFieldExtracted() {
                    @Override
                    public void onResult(String videoUrl) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            if (videoUrl != null && !videoUrl.isEmpty()) {
                                showDebugDetailResult(
                                        "✅ 视频地址提取成功\n\n" + videoUrl,
                                        videoUrl);
                            } else {
                                showDebugDetailResult(
                                        "❌ 未找到视频地址\n\n" +
                                        "请检查：\n" +
                                        "1. 选择器类型是否正确（CSS/XPath/JSON）\n" +
                                        "2. 视频选择器路径是否正确\n" +
                                        "3. 字符串截取标记是否正确", null);
                            }
                        });
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            showDebugDetailResult("❌ 视频提取失败\n\n" + errorMessage, null);
                        });
                    }
                });
    }

    /** 调试详情页正文提取 */
    private void debugDetailContent(String testUrl, String contentSelector,
                                     String titleSelector, String timeSelector,
                                     String imageSelector, String selectorType,
                                     String headersJson, boolean extractEnabled,
                                     String extractStart, String extractEnd,
                                     String filterSelectors) {
        CrawlExecutor.extractDetail(testUrl, selectorType, contentSelector,
                titleSelector, timeSelector, imageSelector,
                extractEnabled,
                extractEnabled ? extractStart : null,
                extractEnabled ? extractEnd : null,
                filterSelectors.isEmpty() ? null : filterSelectors,
                new CrawlExecutor.CallbackDetail() {
                    @Override
                    public void onSuccess(String cleanHtml) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            String preview = cleanHtml.length() > 1000
                                    ? cleanHtml.substring(0, 1000) + "\n\n…（已截断，共 " + cleanHtml.length() + " 字符）"
                                    : cleanHtml;
                            showDebugDetailResult("✅ 正文提取成功\n\n" + preview, null);
                        });
                    }

                    @Override
                    public void onError(String error) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            showDebugDetailResult("❌ 正文提取失败\n\n" + error, null);
                        });
                    }
                });
    }

    /** 执行保存（从校验逻辑中抽出的公共方法） */
    private void doSave(String name, String url, String itemSelector,
                        String titleSelector, String linkSelector,
                        String imageSelector, String timeSelector,
                        String summarySelector, String targetTab,
                        String headersJson, String jsonArrayPath,
                        String detailContent, String detailTitle,
                        String detailTime, String detailImage,
                        String detailVideo) {
        CrawlRule rule;
        if (existingRule != null) {
            rule = existingRule;
            rule.setName(name);
            rule.setUrl(url);
            rule.setItemSelector(itemSelector);
            rule.setTitleSelector(titleSelector);
            rule.setLinkSelector(linkSelector);
            rule.setImageSelector(imageSelector);
            rule.setTimeSelector(timeSelector);
            rule.setSummarySelector(summarySelector);
            rule.setTargetTab(targetTab);
            rule.setSelectorType(currentSelectorType);
            rule.setContentIsJson(cbContentIsJson.isChecked());
            rule.setContentJsonArrayPath(jsonArrayPath.isEmpty() ? null : jsonArrayPath);
            rule.setHeaders(headersJson.isEmpty() ? null : headersJson);
            rule.setDetailContentSelector(detailContent.isEmpty() ? null : detailContent);
            rule.setDetailTitleSelector(detailTitle.isEmpty() ? null : detailTitle);
            rule.setDetailTimeSelector(detailTime.isEmpty() ? null : detailTime);
            rule.setDetailImageSelector(detailImage.isEmpty() ? null : detailImage);
            rule.setDetailVideoSelector(detailVideo.isEmpty() ? null : detailVideo);
            rule.setDetailFilterSelectors(etDetailFilterSelectors.getText().toString().trim().isEmpty()
                    ? null : etDetailFilterSelectors.getText().toString().trim());
            rule.setDetailSelectorType(currentDetailSelectorType);
            rule.setDetailExtractEnabled(cbDetailExtract.isChecked());
            rule.setDetailExtractStartDelimiter(cbDetailExtract.isChecked() ? etDetailExtractStart.getText().toString().trim() : null);
            rule.setDetailExtractEndDelimiter(cbDetailExtract.isChecked() ? etDetailExtractEnd.getText().toString().trim() : null);
            rule.setSearchEnabled(cbSearchMode.isChecked());
            rule.setSearchParamName(cbSearchMode.isChecked() ? etSearchParamName.getText().toString().trim() : null);
            rule.setExtractEnabled(cbExtractMode.isChecked());
            rule.setExtractStartDelimiter(cbExtractMode.isChecked() ? etExtractStart.getText().toString().trim() : null);
            rule.setExtractEndDelimiter(cbExtractMode.isChecked() ? etExtractEnd.getText().toString().trim() : null);
            rule.setWbiSignEnabled(cbWbiSign.isChecked());
            String delayStr = etRequestDelay.getText().toString().trim();
            rule.setRequestDelay(delayStr.isEmpty() ? 0 : Long.parseLong(delayStr));
            String maxStr = etMaxResults.getText().toString().trim();
            rule.setMaxResults(maxStr.isEmpty() ? 0 : Integer.parseInt(maxStr));
            rule.setUserAgents(etUserAgents.getText().toString().trim().isEmpty()
                    ? null : etUserAgents.getText().toString().trim());
            rule.setPaginationEnabled(cbPagination.isChecked());
            rule.setPaginationParamName(cbPagination.isChecked() ? etPaginationParam.getText().toString().trim() : null);
            String pageMaxStr = etPaginationMax.getText().toString().trim();
            rule.setPaginationMaxPages(pageMaxStr.isEmpty() ? 0 : Integer.parseInt(pageMaxStr));
            rule.setExtendsRuleName(etExtendsRule.getText().toString().trim().isEmpty()
                    ? null : etExtendsRule.getText().toString().trim());
        } else {
            rule = new CrawlRule(name, url, itemSelector, titleSelector,
                    linkSelector, imageSelector, timeSelector,
                    summarySelector, targetTab);
            rule.setSelectorType(currentSelectorType);
            rule.setContentIsJson(cbContentIsJson.isChecked());
            rule.setContentJsonArrayPath(jsonArrayPath.isEmpty() ? null : jsonArrayPath);
            rule.setHeaders(headersJson.isEmpty() ? null : headersJson);
            rule.setDetailContentSelector(detailContent.isEmpty() ? null : detailContent);
            rule.setDetailTitleSelector(detailTitle.isEmpty() ? null : detailTitle);
            rule.setDetailTimeSelector(detailTime.isEmpty() ? null : detailTime);
            rule.setDetailImageSelector(detailImage.isEmpty() ? null : detailImage);
            rule.setDetailVideoSelector(detailVideo.isEmpty() ? null : detailVideo);
            rule.setDetailFilterSelectors(etDetailFilterSelectors.getText().toString().trim().isEmpty()
                    ? null : etDetailFilterSelectors.getText().toString().trim());
            rule.setDetailSelectorType(currentDetailSelectorType);
            rule.setDetailExtractEnabled(cbDetailExtract.isChecked());
            rule.setDetailExtractStartDelimiter(cbDetailExtract.isChecked() ? etDetailExtractStart.getText().toString().trim() : null);
            rule.setDetailExtractEndDelimiter(cbDetailExtract.isChecked() ? etDetailExtractEnd.getText().toString().trim() : null);
            rule.setSearchEnabled(cbSearchMode.isChecked());
            rule.setSearchParamName(cbSearchMode.isChecked() ? etSearchParamName.getText().toString().trim() : null);
            rule.setExtractEnabled(cbExtractMode.isChecked());
            rule.setExtractStartDelimiter(cbExtractMode.isChecked() ? etExtractStart.getText().toString().trim() : null);
            rule.setExtractEndDelimiter(cbExtractMode.isChecked() ? etExtractEnd.getText().toString().trim() : null);
            rule.setWbiSignEnabled(cbWbiSign.isChecked());
            String delayStr = etRequestDelay.getText().toString().trim();
            rule.setRequestDelay(delayStr.isEmpty() ? 0 : Long.parseLong(delayStr));
            String maxStr = etMaxResults.getText().toString().trim();
            rule.setMaxResults(maxStr.isEmpty() ? 0 : Integer.parseInt(maxStr));
            rule.setUserAgents(etUserAgents.getText().toString().trim().isEmpty()
                    ? null : etUserAgents.getText().toString().trim());
            rule.setPaginationEnabled(cbPagination.isChecked());
            rule.setPaginationParamName(cbPagination.isChecked() ? etPaginationParam.getText().toString().trim() : null);
            String pageMaxStr = etPaginationMax.getText().toString().trim();
            rule.setPaginationMaxPages(pageMaxStr.isEmpty() ? 0 : Integer.parseInt(pageMaxStr));
            rule.setExtendsRuleName(etExtendsRule.getText().toString().trim().isEmpty()
                    ? null : etExtendsRule.getText().toString().trim());
        }
        if (listener != null) listener.onSave(rule);
    }

    /** 展示详情页调试结果弹窗 */
    private void showDebugDetailResult(String message, String videoUrl) {
        if (getActivity() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle("详情页调试")
                .setMessage(message)
                .setPositiveButton("确定", null);
        if (videoUrl != null && !videoUrl.isEmpty()) {
            builder.setNeutralButton("▶ 播放测试", (d, w) -> {
                openVideoPlayer(videoUrl, "详情页调试");
            });
            builder.setNegativeButton("复制地址", (d, w) -> {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                android.content.ClipData clip = android.content.ClipData.newPlainText("video_url", videoUrl);
                if (cm != null) {
                    cm.setPrimaryClip(clip);
                    Toast.makeText(getContext(), "已复制到剪贴板", Toast.LENGTH_SHORT).show();
                }
            });
        }
        builder.show();
    }

    /** 执行调试爬取（从验证逻辑中抽出的公共方法） */
    private void doDebug(String url, String itemSelector, String titleSelector,
                         String linkSelector, String imageSelector, String timeSelector,
                         String summarySelector, String headersJson, String jsonArrayPath) {
        Toast.makeText(getContext(), R.string.rule_debugging, Toast.LENGTH_SHORT).show();

        int debugMaxResults;
        try {
            debugMaxResults = Integer.parseInt(etMaxResults.getText().toString().trim());
        } catch (NumberFormatException e) {
            debugMaxResults = 0;
        }

        String preprocessedUrl = CrawlExecutor.preprocessString(url);

        CrawlExecutor.debug(url, currentSelectorType,
                itemSelector, titleSelector, linkSelector,
                imageSelector, timeSelector, summarySelector,
                headersJson.isEmpty() ? null : headersJson,
                cbContentIsJson.isChecked(),
                jsonArrayPath.isEmpty() ? null : jsonArrayPath,
                cbExtractMode.isChecked(),
                etExtractStart.getText().toString().trim(),
                etExtractEnd.getText().toString().trim(),
                cbWbiSign.isChecked(),
                debugMaxResults,
                etUserAgents.getText().toString().trim().isEmpty()
                        ? null : etUserAgents.getText().toString().trim(),
                new CrawlExecutor.DebugCallback() {
                    private String lastRawBody;

                    @Override
                    public void onRawResponse(String rawBody) {
                        lastRawBody = rawBody;
                    }

                    @Override
                    public void onResult(List<NewsItem> items) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            showDebugResultDialog(items, lastRawBody, preprocessedUrl);
                        });
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            showDebugErrorDialog(errorMessage, lastRawBody, preprocessedUrl);
                        });
                    }
                });
    }

    /**
     * 选择器语法校验：CSS/XPath 选择器格式检查
     * @return null 表示通过，非 null 返回警告文本
     */
    private String validateSelectors(String selectorType,
                                      String itemSelector, String titleSelector,
                                      String linkSelector, String imageSelector,
                                      String timeSelector, String summarySelector) {
        if (!"css".equalsIgnoreCase(selectorType)) return null; // 只校验 CSS 模式
        StringBuilder warns = new StringBuilder();

        // 检查 CSS 选择器语法：用 Jsoup 尝试解析
        String[] selectors = {itemSelector, titleSelector, linkSelector};
        String[] names = {"列表项", "标题", "链接"};
        if (imageSelector != null && !imageSelector.isEmpty()) {
            selectors = new String[]{itemSelector, titleSelector, linkSelector, imageSelector};
            names = new String[]{"列表项", "标题", "链接", "图片"};
        }

        for (int i = 0; i < selectors.length; i++) {
            String sel = selectors[i];
            if (sel.contains("||")) continue; // || 拼接不校验
            // 剥离 @@attr 和 @@between 指令
            String cssPart = sel;
            int atIdx = sel.indexOf("@@");
            if (atIdx > 0) cssPart = sel.substring(0, atIdx);
            if (cssPart == null || cssPart.trim().isEmpty()) continue;
            try {
                org.jsoup.Jsoup.parse("<div></div>").select(cssPart.trim());
            } catch (Exception e) {
                if (warns.length() > 0) warns.append("\n");
                warns.append("【").append(names[i]).append("】选择器语法可能有问题: ")
                        .append(cssPart.trim()).append("\n  ").append(e.getMessage());
            }
        }
        return warns.length() > 0 ? warns.toString() : null;
    }

    /** 弹出 Dialog 展示调试结果（完整字段） */
    private void showDebugResultDialog(List<NewsItem> items, String rawBody, String preprocessedUrl) {
        if (getContext() == null) return;

        // 构建显示文本
        StringBuilder sb = new StringBuilder();
        sb.append("📌 实际请求 URL:\n").append(preprocessedUrl).append("\n\n");
        for (int i = 0; i < items.size(); i++) {
            NewsItem item = items.get(i);
            sb.append("━━━ 第 ").append(i + 1).append(" 条 ━━━\n");
            sb.append("📰 标题: ").append(nullToPlaceholder(item.getTitle())).append("\n");
            sb.append("🔗 链接: ").append(nullToPlaceholder(item.getDetailUrl())).append("\n");
            sb.append("🖼️ 图片: ").append(nullToPlaceholder(item.getImageUrl())).append("\n");
            sb.append("⏰ 时间: ").append(nullToPlaceholder(item.getTime())).append("\n");
            sb.append("📝 摘要: ").append(nullToPlaceholder(item.getSummary())).append("\n\n");
        }

        String title = getString(R.string.rule_debug_result, items.size());
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setMessage(sb.toString())
                .setPositiveButton("确定", null)
                .setNeutralButton("复制结果", (d, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    android.content.ClipData clip = android.content.ClipData.newPlainText("debug", sb.toString());
                    if (cm != null) {
                        cm.setPrimaryClip(clip);
                        Toast.makeText(getContext(), "已复制到剪贴板", Toast.LENGTH_SHORT).show();
                    }
                });
        if (rawBody != null) {
            builder.setNegativeButton("📄 原始响应", (d, w) -> showRawBodyDialog(rawBody));
        }
        builder.show();
    }

    private static String nullToPlaceholder(String s) {
        return (s != null && !s.isEmpty()) ? s : "(空)";
    }

    /** 弹出 Dialog 展示调试错误 */
    private void showDebugErrorDialog(String errorMessage, String rawBody, String preprocessedUrl) {
        if (getContext() == null) return;
        String msg = "📌 实际请求 URL:\n" + preprocessedUrl + "\n\n" + errorMessage;
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle("❌ 调试失败")
                .setMessage(msg)
                .setPositiveButton("确定", null);
        if (rawBody != null) {
            builder.setNegativeButton("📄 原始响应", (d, w) -> showRawBodyDialog(rawBody));
        }
        builder.show();
    }

    /** 展示原始响应体 */
    private void showRawBodyDialog(String rawBody) {
        if (getContext() == null) return;
        // 截取前 5000 字符防止 OOM
        String display = rawBody.length() > 5000
                ? rawBody.substring(0, 5000) + "\n\n…（已截断，共 " + rawBody.length() + " 字符）"
                : rawBody;
        new AlertDialog.Builder(requireContext())
                .setTitle("📄 原始响应")
                .setMessage(display)
                .setPositiveButton("确定", null)
                .setNeutralButton("复制全部", (d, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    android.content.ClipData clip = android.content.ClipData.newPlainText("raw_response", rawBody);
                    if (cm != null) {
                        cm.setPrimaryClip(clip);
                        Toast.makeText(getContext(), "已复制到剪贴板", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void updateHelpContent(String type, boolean contentIsJson, TextView title, TextView content) {
        if ("json".equals(type)) {
            title.setText("📖 用法与示例（JSON 路径）");
            content.setText(
                    "▼ 列表项 (itemSelector):\n" +
                    "  data.list            ← 数组 data.list\n" +
                    "  data.modules[0].radios ← 取第1个\n" +
                    "  result.articles      ← 直接数组名\n\n" +
                    "▼ 标题 (titleSelector):\n" +
                    "  title                ← 直接字段\n" +
                    "  title_info.text      ← 嵌套路径\n" +
                    "  author[0].name       ← 取数组第1项\n\n" +
                    "▼ 链接 (linkSelector):\n" +
                    "  url                  ← 直接字段\n" +
                    "  link.path            ← 嵌套路径\n" +
                    "  自动拼接绝对 URL\n\n" +
                    "▼ 图片 (imageSelector):\n" +
                    "  cover                ← 直接字段\n" +
                    "  thumbnail.url        ← 嵌套路径\n\n" +
                    "▼ 时间 / 摘要:\n" +
                    "  time, publish_time\n" +
                    "  summary, description\n" +
                    "  tags                 ← 数组自动逗号连接\n" +
                    "  start||end           ← 多字段空格拼接\n" +
                    "  start||-||end       ← 自定义分隔符\n\n" +
                    "💡 提示:\n" +
                    "• [N] 取数组第 N+1 个元素（从0开始）\n" +
                    "• 路径不存在返回空，不崩溃\n" +
                    "• 纯量数组自动展开为逗号分隔\n" +
                    "• field1||sep||field2 拼接多字段\n\n" +
                    "━━━ 占位符（URL 和请求头中可用） ━━━\n" +
                    "{timestamp}  当前时间戳(秒)\n" +
                    "{random}     随机6位数字\n" +
                    "{yyyyMMdd}   今日日期(20250315)\n" +
                    "{yyyy-MM-dd} 今日日期(2025-03-15)\n" +
                    "{yyyyMMdd-1} 昨天, +7=一周后\n\n" +
                    "━━━ 子串截取 @@between ━━━\n" +
                    "字段@@between(前缀,后缀) 从属性值中间截取\n" +
                    "例: data.url@@between([,]) → 去掉首尾[]\n" +
                    "注意: 参数中的逗号用 \\, 转义" +
                    ""
            );
        } else if ("xpath".equals(type)) {
            title.setText("📖 用法与示例（XPath）");
            content.setText(
                    "▼ 列表项 (itemSelector):\n" +
                    "  //div[@class='item']       ← 所有 item\n" +
                    "  //ul/li                    ← 所有 li\n" +
                    "  (//div[@class='list'])[1]//li  ← 第1个list\n\n" +
                    "▼ 标题 (titleSelector) - 取文本:\n" +
                    "  .//h2[@class='title']     ← 相对路径\n" +
                    "  .//a                      ← 取链接文本\n\n" +
                    "▼ 链接 (linkSelector):\n" +
                    "  .//a/@href                ← href属性\n" +
                    "  .//a/@data-url            ← data-url属性\n\n" +
                    "▼ 图片 (imageSelector):\n" +
                    "  .//img/@src               ← src属性\n" +
                    "  .//img/@data-src          ← 懒加载\n" +
                    "  .//img/@data-original     ← 懒加载\n\n" +
                    "▼ 时间 / 摘要 - 取文本:\n" +
                    "  .//span[@class='time']\n" +
                    "  .//p[@class='desc']\n\n" +
                    "💡 提示:\n" +
                    "• 以 .// 开头表示相对当前列表项\n" +
                    "• @href / @src / @data-src 等属性直接写\n" +
                    "• 支持任意属性: @data-xxx\n\n" +
                    "━━━ 占位符（URL 和请求头中可用） ━━━\n" +
                    "{timestamp}  当前时间戳(秒)\n" +
                    "{random}     随机6位数字\n" +
                    "{yyyyMMdd}   今日日期(20250315)\n" +
                    "{yyyy-MM-dd} 今日日期(2025-03-15)\n" +
                    "{yyyyMMdd-1} 昨天, +7=一周后\n\n" +
                    "━━━ 子串截取 @@between ━━━\n" +
                    "字段@@between(前缀,后缀) 从属性值中间截取\n" +
                    "例: .//a/@href@@between(/id/,?) → 提取URL中的ID"
            );
        } else if (contentIsJson) {
            title.setText("📖 CSS 选中 → JSON 解析");
            content.setText(
                    "▼ 列表项 (itemSelector):\n" +
                    "  用 CSS 选择包含 JSON 的容器元素\n" +
                    "  script.json-data     ← 取标签内 JSON\n" +
                    "  span#app-state       ← span内是JSON\n\n" +
                    "▼ 标题/链接/图片/时间/摘要:\n" +
                    "  全部改为写 JSON 路径，同 JSON 模式\n" +
                    "  title                ← 直接字段\n" +
                    "  data.title_info.text  ← 嵌套路径\n" +
                    "  url, cover, time      ← 各字段路径\n\n" +
                    "💡 工作流程:\n" +
                    "1. CSS 选择器选中含 JSON 的 HTML 元素\n" +
                    "2. 取其 text() 内容作为 JSON 解析\n" +
                    "3. 用 JSON 路径从解析结果中提取字段\n" +
                    "4. 支持 || 拼接语法\n" +
                    "例: span包含 {\"title\":\"...\",\"url\":\"...\"} →\n" +
                    "   itemSelector=span\n" +
                    "   titleSelector=title, linkSelector=url\n\n" +
                    "━━━ 占位符（URL 和请求头中可用） ━━━\n" +
                    "{timestamp}  当前时间戳(秒)\n" +
                    "{random}     随机6位数字\n" +
                    "{yyyyMMdd}   今日日期(20250315)\n" +
                    "{yyyy-MM-dd} 今日日期(2025-03-15)\n" +
                    "{yyyyMMdd-1} 昨天, +7=一周后\n\n" +
                    "━━━ 子串截取 @@between ━━━\n" +
                    "字段@@between(前缀,后缀) 从属性值中间截取\n" +
                    "例: cover@@between(thumb:,|url) → 取封面图URL"
            );
        } else {
            title.setText("📖 用法与示例（CSS）");
            content.setText(
                    "▼ 列表项 (itemSelector):\n" +
                    "  .news-item              ← class\n" +
                    "  div.article, ul > li    ← 组合选择器\n" +
                    "  .list .item             ← 后代选择器\n\n" +
                    "▼ 标题 (titleSelector):\n" +
                    "  h2.title                ← 默认取 text()\n" +
                    "  h3 a                    ← 嵌套选择\n" +
                    "  a@@html                 ← 取 innerHTML\n\n" +
                    "▼ 链接 (linkSelector):\n" +
                    "  a                       ← 默认取 href\n" +
                    "  a@@data-url             ← 取 data-url\n" +
                    "  a@@html                 ← 取 innerHTML\n\n" +
                    "▼ 图片 (imageSelector):\n" +
                    "  img                     ← 自动尝试:\n" +
                    "                            src → data-src\n" +
                    "                            → data-original\n" +
                    "  img@@data-src           ← 指定属性\n" +
                    "  div.cover@@style        ← 从style取\n\n" +
                    "▼ 时间 / 摘要:\n" +
                    "  .time, .date            ← text()\n" +
                    "  span@@data-time         ← 属性取值\n" +
                    "  .desc@@html             ← innerHTML\n" +
                    "  .start||-||.end         ← 多选择器拼接\n\n" +
                    "▼ @@text() 取纯文本:\n" +
                    "  script@@text()          ← 取脚本内容\n" +
                    "  script@@text()@@between(url\":\",\")\n" +
                    "                          ← 从脚本截取URL\n\n" +
                    "💡 提示:\n" +
                    "• @@attr 语法: 选择器@@属性名\n" +
                    "  (如 img@@data-src)\n" +
                    "• @@html 取 innerHTML\n" +
                    "• @@text() 取纯文本（常用于 script 标签）\n" +
                    "• 图片默认自动回退 data-src 等懒加载属性\n" +
                    "• 选择器1||sep||选择器2 拼接多字段\n" +
                    "• @@attr@@between(前缀,后缀) 从属性值截取\n" +
                    "  例: a@@href@@between(/detail/,?) → 取中间ID\n" +
                    "  例: img@@data-src@@between(thumb:,|url)\n" +
                    "  例: script@@text()@@between(url\":\",\")\n\n" +
                    "━━━ 占位符（URL 和请求头中可用） ━━━\n" +
                    "{timestamp}  当前时间戳(秒)\n" +
                    "{random}     随机6位数字\n" +
                    "{yyyyMMdd}   今日日期(20250315)\n" +
                    "{yyyy-MM-dd} 今日日期(2025-03-15)\n" +
                    "{yyyyMMdd-1} 昨天, +7=一周后\n\n" +
                    "━━━ 子串截取 @@between ━━━\n" +
                    "字段@@between(前缀,后缀) 从属性值中间截取\n" +
                    "CSS/XPath/JSON 三种模式的所有字段均支持\n" +
                    "例: a@@href@@between(/id/,?) → 提取URL中的ID\n" +
                    "例: img@@data-src@@between(thumb:,|url)\n" +
                    "例: data.url@@between([,]) → 去掉首尾[]"
            );
        }
    }

    /** 根据选择器类型和 contentIsJson 状态，更新各输入框的 hint */
    private void updateHints(String type, boolean contentIsJson,
                              EditText etItem, EditText etTitle, EditText etLink,
                              EditText etImage, EditText etTime, EditText etSummary) {
        if ("xpath".equals(type)) {
            etItem.setHint("//div[@class='item']");
            etTitle.setHint(".//h2[@class='title']");
            etLink.setHint(".//a/@href");
            etImage.setHint(".//img/@src（可选）");
            etTime.setHint(".//span[@class='time']（可选）");
            etSummary.setHint(".//p[@class='desc']（可选）");
        } else if ("json".equals(type) || contentIsJson) {
            // JSON模式 或 CSS+内容为JSON：字段改为JSON路径
            etItem.setHint("data.list 或 articles");
            etTitle.setHint("title 或 title_info.text");
            etLink.setHint("url 或 link.path");
            etImage.setHint("cover 或 thumbnail（可选）");
            etTime.setHint("time 或 publish_time（可选）");
            etSummary.setHint("summary 或 description（可选）");
        } else {
            // 普通CSS模式
            etItem.setHint(".news-list > .item");
            etTitle.setHint("h2.title");
            etLink.setHint("a");
            etImage.setHint("img（可选）");
            etTime.setHint(".time（可选）");
            etSummary.setHint(".desc（可选）");
        }
    }

    /** 继承字段视觉提示：子规则该字段为空时，用灰色 hint 显示父规则的值 */
    private void setInheritedHint(EditText et, String childValue, String parentValue) {
        if ((childValue == null || childValue.isEmpty()) && parentValue != null && !parentValue.isEmpty()) {
            et.setHint("继承自父规则: " + parentValue);
        }
    }
}
