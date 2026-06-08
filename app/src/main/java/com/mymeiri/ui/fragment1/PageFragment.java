package com.mymeiri.ui.fragment1;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.gson.reflect.TypeToken;
import com.mymeiri.R;
import com.mymeiri.rule.CrawlResultCache;
import com.mymeiri.rule.CrawlRule;
import com.mymeiri.rule.executor.CrawlExecutor;
import com.mymeiri.service.MediaPlaybackService;
import com.mymeiri.util.AppGson;

import java.util.List;

/**
 * ViewPager2 的单个标签页 - 显示一个新闻列表
 * 数据从父 Fragment（Fragment1）的 ViewModel 获取
 * 下拉刷新时查找对应规则并重新爬取（非仅读缓存）
 */
public class PageFragment extends Fragment {

    private static final String ARG_POSITION = "page_position";
    private static final String ARG_TAB_NAME = "tab_name";

    private static final String RULES_PREFS = "crawl_rules";
    private static final String RULES_KEY = "rules_list";

    private RecyclerView recyclerView;
    private NewsAdapter adapter;
    private SwipeRefreshLayout swipeRefresh;
    private int pagePosition;
    private String tabName;

    // ========== 搜索模式相关 ==========
    private LinearLayout searchBarContainer;
    private EditText etSearchKeyword;
    private Button btnSearchSubmit;
    /** 当前规则是否为搜索规则 */
    private boolean isSearchRule;
    /** 当前搜索关键词（用于重新搜索） */
    private String currentKeyword;
    /** 搜索结果（在搜索模式下直接管理，不通过 ViewModel） */
    private List<NewsItem> searchResults;

    public static PageFragment newInstance(int position, String tabName) {
        PageFragment fragment = new PageFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_POSITION, position);
        args.putString(ARG_TAB_NAME, tabName);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            pagePosition = getArguments().getInt(ARG_POSITION, 0);
            tabName = getArguments().getString(ARG_TAB_NAME, "");
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_page, container, false);

        recyclerView = root.findViewById(R.id.rv_news_list);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setPadding(
            recyclerView.getPaddingLeft(),
            recyclerView.getPaddingTop(),
            recyclerView.getPaddingRight(),
            getResources().getDimensionPixelSize(R.dimen.spacing_xl));

        // 搜索栏
        searchBarContainer = root.findViewById(R.id.search_bar_container);
        etSearchKeyword = root.findViewById(R.id.et_search_keyword);
        btnSearchSubmit = root.findViewById(R.id.btn_search_submit);

        // 下拉刷新
        swipeRefresh = root.findViewById(R.id.swipe_refresh);
        swipeRefresh.setColorSchemeColors(
                getResources().getColor(R.color.primary),
                getResources().getColor(R.color.secondary));

        // 检查当前 Tab 是否为搜索规则
        CrawlRule rule = findRuleByTabName(tabName);
        isSearchRule = (rule != null && rule.isSearchEnabled());

        if (isSearchRule) {
            // ========== 搜索模式 ==========
            searchBarContainer.setVisibility(View.VISIBLE);
            swipeRefresh.setEnabled(false); // 搜索模式下禁用下拉刷新

            // 初始显示空列表
            adapter = new NewsAdapter(getContext(), new java.util.ArrayList<>());
            recyclerView.setAdapter(adapter);

            // 搜索按钮点击
            btnSearchSubmit.setOnClickListener(v -> doSearch());

            // 键盘回车搜索
            etSearchKeyword.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                    doSearch();
                    return true;
                }
                return false;
            });
        } else {
            // ========== 普通模式 ==========
            swipeRefresh.setOnRefreshListener(this::refreshData);

            // 从 Fragment1 的 ViewModel 获取数据
            Fragment1ViewModel viewModel = new ViewModelProvider(requireParentFragment())
                    .get(Fragment1ViewModel.class);
            viewModel.getPageList().observe(getViewLifecycleOwner(), pageItems -> {
                if (pagePosition < pageItems.size()) {
                    List<NewsItem> news = pageItems.get(pagePosition).getNewsList();
                    if (adapter == null) {
                        adapter = new NewsAdapter(getContext(), news);
                        recyclerView.setAdapter(adapter);
                    } else {
                        adapter.setData(news);
                    }
                }
            });
        }

        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        // 进入页面时刷新列表高亮：检查是否有正在播放的条目
        if (adapter != null) {
            adapter.setPlayingPageUrl(MediaPlaybackService.getStaticCurrentPageUrl());
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        // adapter 置空，防止下拉刷新回调时操作已销毁的 View
        adapter = null;
    }

    // ==================== 下拉刷新 ====================

    /**
     * 下拉刷新：查找当前 Tab 对应的爬虫规则，用最新配置重新爬取
     * 如果找不到规则或未启用，仅停止刷新（不读缓存）
     * 搜索规则禁用下拉刷新，由用户手动搜索
     */
    private void refreshData() {
        if (tabName == null || tabName.isEmpty()) {
            swipeRefresh.setRefreshing(false);
            return;
        }

        CrawlRule rule = findRuleByTabName(tabName);

        // 搜索规则不走自动刷新
        if (rule != null && rule.isSearchEnabled()) {
            swipeRefresh.setRefreshing(false);
            return;
        }

        if (rule != null && rule.isEnabled() && isValidRule(rule)) {
            // 有有效规则 → 重新爬取
            reCrawl(rule);
        } else {
            // 无规则或未启用 → 仅停止刷新
            loadFromCache();
        }
    }

    /** 用规则重新爬取数据 */
    private void reCrawl(CrawlRule rule) {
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
                        postResult(items);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        // 爬取失败 → 降级显示缓存数据
                        showToastAndLoadCache("刷新失败: " + errorMessage);
                    }

                    private void postResult(List<NewsItem> items) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            swipeRefresh.setRefreshing(false);
                            Fragment1ViewModel vm = new ViewModelProvider(requireParentFragment())
                                    .get(Fragment1ViewModel.class);
                            vm.mergePageData(pagePosition, items);
                        });
                    }

                    private void showToastAndLoadCache(String msg) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            swipeRefresh.setRefreshing(false);
                            // 从 CrawlResultCache 读取该 Tab 的缓存数据
                            List<NewsItem> cached = CrawlResultCache.get(tabName);
                            if (cached != null && !cached.isEmpty()) {
                                // 有缓存数据 → 显示缓存
                                Fragment1ViewModel vm = new ViewModelProvider(requireParentFragment())
                                        .get(Fragment1ViewModel.class);
                                vm.mergePageData(pagePosition, cached);
                                Toast.makeText(getContext(),
                                        msg + "（显示缓存数据）", Toast.LENGTH_SHORT).show();
                            } else {
                                // 无缓存 → 仅提示
                                Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }
        );
    }

    /** 从缓存加载数据（规则不可用或爬取失败时降级使用） */
    private void loadFromCache() {
        swipeRefresh.setRefreshing(false);
        List<NewsItem> cached = CrawlResultCache.get(tabName);
        if (cached != null && !cached.isEmpty() && getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                Fragment1ViewModel vm = new ViewModelProvider(requireParentFragment())
                        .get(Fragment1ViewModel.class);
                vm.mergePageData(pagePosition, cached);
            });
        }
    }

    // ==================== 搜索模式 ====================

    /**
     * 执行搜索：获取关键词，构造完整 URL，执行爬取
     */
    private void doSearch() {
        String keyword = etSearchKeyword.getText().toString().trim();
        if (keyword.isEmpty()) {
            Toast.makeText(getContext(), "请输入搜索关键词", Toast.LENGTH_SHORT).show();
            return;
        }

        CrawlRule rule = findRuleByTabName(tabName);
        if (rule == null || !rule.isSearchEnabled()) {
            Toast.makeText(getContext(), "未找到搜索规则", Toast.LENGTH_SHORT).show();
            return;
        }

        currentKeyword = keyword;

        // 构造完整 URL：baseUrl + URL编码后的关键词
        String encodedKeyword;
        try {
            encodedKeyword = java.net.URLEncoder.encode(keyword, "UTF-8");
        } catch (Exception e) {
            encodedKeyword = keyword;
        }
        String fullUrl = rule.getUrl() + encodedKeyword;

        // 禁用按钮，防止重复点击
        btnSearchSubmit.setEnabled(false);
        btnSearchSubmit.setText("搜索中…");

        // 执行爬取
        String detailSelectorsJson = buildDetailSelectorsJson(rule);
        CrawlExecutor.execute(
                fullUrl, rule.getSelectorType(),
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
                false, null, 0, false, // 搜索模式下不分页
                new CrawlExecutor.Callback() {
                    @Override
                    public void onSuccess(List<NewsItem> items) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            searchResults = items;
                            if (adapter != null) {
                                adapter.setData(items);
                            }
                            btnSearchSubmit.setEnabled(true);
                            btnSearchSubmit.setText("搜索");
                            Toast.makeText(getContext(),
                                    "搜索完成，共 " + items.size() + " 条结果",
                                    Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (getActivity() == null) return;
                        getActivity().runOnUiThread(() -> {
                            btnSearchSubmit.setEnabled(true);
                            btnSearchSubmit.setText("搜索");
                            Toast.makeText(getContext(),
                                    "搜索失败: " + errorMessage,
                                    Toast.LENGTH_LONG).show();
                        });
                    }
                }
        );
    }

    // ==================== 规则查找 ====================

    /** 根据目标 Tab 名找到对应的爬虫规则 */
    private CrawlRule findRuleByTabName(String targetTab) {
        if (targetTab == null) return null;
        List<CrawlRule> rules = loadRules();
        for (CrawlRule r : rules) {
            if (targetTab.equals(r.getTargetTab())) {
                return r;
            }
        }
        return null;
    }

    /** 规则是否完整可用（必要的选择器不为空） */
    private boolean isValidRule(CrawlRule rule) {
        return rule.getUrl() != null && !rule.getUrl().isEmpty()
                && rule.getItemSelector() != null && !rule.getItemSelector().isEmpty()
                && rule.getTitleSelector() != null && !rule.getTitleSelector().isEmpty()
                && rule.getLinkSelector() != null && !rule.getLinkSelector().isEmpty();
    }

    /** 从 SharedPreferences 读取规则列表 */
    private List<CrawlRule> loadRules() {
        if (getContext() == null) return java.util.Collections.emptyList();
        SharedPreferences prefs = getContext()
                .getSharedPreferences(RULES_PREFS, Context.MODE_PRIVATE);
        String json = prefs.getString(RULES_KEY, "[]");
        List<CrawlRule> rules = AppGson.get().fromJson(json,
                new TypeToken<List<CrawlRule>>(){}.getType());
        return rules != null ? rules : java.util.Collections.emptyList();
    }

    /** 更新当前页面的新闻列表 */
    public void updateNews(List<NewsItem> newList) {
        if (adapter != null) {
            adapter.setData(newList);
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
