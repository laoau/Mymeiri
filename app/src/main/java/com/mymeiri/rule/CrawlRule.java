package com.mymeiri.rule;

/**
 * 爬虫规则数据模型 - 纯 POJO，通过 Gson 序列化为 JSON 存储到 SharedPreferences
 * 每条规则定义如何从一个网页中提取新闻列表数据
 */
public class CrawlRule {

    /** 规则唯一 ID，自增 */
    private int id;
    /** 规则名称，用于在列表中显示 */
    private String name;
    /** 目标网页 URL */
    private String url;
    /** 列表项选择器：选取每条新闻的外层容器元素 */
    private String itemSelector;
    /** 标题选择器：在列表项内提取标题文本 */
    private String titleSelector;
    /** 链接选择器：在列表项内提取详情页链接 */
    private String linkSelector;
    /** 图片选择器：在列表项内提取图片地址（可选） */
    private String imageSelector;
    /** 时间选择器：在列表项内提取发布时间（可选） */
    private String timeSelector;
    /** 摘要选择器：在列表项内提取内容摘要（可选） */
    private String summarySelector;
    /** 选择器类型："css" 或 "xpath" */
    private String selectorType = "css";
    /** 是否启用：启用的规则可在首页 Tab 中自动运行 */
    private boolean enabled;
    /** 上次运行时间（毫秒时间戳） */
    private long lastRunTime;
    /** 上次运行结果摘要，如 "成功(12条)" 或 "失败: 超时" */
    private String lastRunSummary;
    /** 运行总次数 */
    private int runCount;
    /** 目标 Tab 名称：抓取的新闻归入首页的哪个标签页 */
    private String targetTab;
    /** JSON格式的自定义请求头，如 {"Referer":"https://...", "Cookie":"..."} */
    private String headers;
    /** CSS模式时：选中元素的文本内容是否为JSON，需要进一步用JSON路径解析 */
    private boolean contentIsJson;
    /** CSS+内容为JSON时：JSON中列表数组的路径，如 props.pageProps.data.list */
    private String contentJsonArrayPath;

    // ========== 详情页字符串截取模式 ==========
    /** 详情页是否启用字符串截取：提取开始~结束标记之间的内容，再用选择器解析 */
    private boolean detailExtractEnabled;
    /** 详情页截取开始标记 */
    private String detailExtractStartDelimiter;
    /** 详情页截取结束标记 */
    private String detailExtractEndDelimiter;

    // ========== 详情页选择器 ==========
    /** 详情页正文选择器（CSS/XPath，参照 selectorType） */
    private String detailContentSelector;
    /** 详情页标题选择器（可选，默认用 og:title 或 h1） */
    private String detailTitleSelector;
    /** 详情页时间选择器（可选） */
    private String detailTimeSelector;
    /** 详情页图片选择器（可选） */
    private String detailImageSelector;
    /** 详情页视频选择器（可选）- 从详情页提取视频播放地址 */
    private String detailVideoSelector;

    // ========== 详情页过滤标签 ==========
    /** 详情页内容过滤选择器：多个 CSS 选择器用逗号分隔，提取正文后自动移除匹配的元素（如"免责声明"） */
    private String detailFilterSelectors;

    // ========== 搜索模式 ==========
    /** 是否为搜索规则：开启后首页对应 Tab 页会显示搜索栏，用户输入关键词拼接 URL 执行搜索 */
    private boolean searchEnabled;
    /** 搜索参数名，如 "keyword"（仅 searchEnabled=true 时使用，URL 末尾拼接到该参数） */
    private String searchParamName;

    // ========== 字符串截取模式 ==========
    /** 是否启用字符串截取：从网页源码中截取开始标记和结束标记之间的内容作为 JSON 解析 */
    private boolean extractEnabled;
    /** 截取开始标记 */
    private String extractStartDelimiter;
    /** 截取结束标记 */
    private String extractEndDelimiter;
    /** 是否启用 Bilibili WBI 签名（动态计算 w_rid + wts） */
    private boolean wbiSignEnabled;
    /** 请求间隔（毫秒），同一规则两次抓取之间的最小间隔，避免被反爬 */
    private long requestDelay;
    /** 每次抓取保留的最大结果数（0 表示不限制） */
    private int maxResults;

    // ========== 随机 User-Agent 池 ==========
    /** JSON 数组格式的用户代理列表，如 ["UA1","UA2"]，为 null 时使用默认 UA */
    private String userAgents;

    // ========== 分页遍历 ==========
    /** 是否启用分页 */
    private boolean paginationEnabled;
    /** URL 查询参数名，如 "page"、"p"、"offset" */
    private String paginationParamName;
    /** 最大页数（安全上限），默认 20 */
    private int paginationMaxPages;
    /** 分页去重是否同时按标题去重 */
    private boolean paginationDedupByTitle;

    // ========== 规则继承 ==========
    /** 继承的规则名称（模板规则的 name），null 表示不继承 */
    private String extendsRuleName;

    public CrawlRule() {}

    public CrawlRule(String name, String url, String itemSelector, String titleSelector,
                     String linkSelector, String imageSelector, String timeSelector,
                     String summarySelector, String targetTab) {
        this.name = name;
        this.url = url;
        this.itemSelector = itemSelector;
        this.titleSelector = titleSelector;
        this.linkSelector = linkSelector;
        this.imageSelector = imageSelector;
        this.timeSelector = timeSelector;
        this.summarySelector = summarySelector;
        this.targetTab = targetTab;
        this.enabled = false;
        this.lastRunTime = 0;
        this.runCount = 0;
    }

    // ==================== Getter / Setter ====================

    /** 规则唯一 ID */
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    /** 规则名称 */
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    /** 目标网页 URL */
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    /** 列表项选择器 */
    public String getItemSelector() { return itemSelector; }
    public void setItemSelector(String itemSelector) { this.itemSelector = itemSelector; }

    /** 标题选择器 */
    public String getTitleSelector() { return titleSelector; }
    public void setTitleSelector(String titleSelector) { this.titleSelector = titleSelector; }

    /** 链接选择器 */
    public String getLinkSelector() { return linkSelector; }
    public void setLinkSelector(String linkSelector) { this.linkSelector = linkSelector; }

    /** 图片选择器 */
    public String getImageSelector() { return imageSelector; }
    public void setImageSelector(String imageSelector) { this.imageSelector = imageSelector; }

    /** 时间选择器 */
    public String getTimeSelector() { return timeSelector; }
    public void setTimeSelector(String timeSelector) { this.timeSelector = timeSelector; }

    /** 摘要选择器 */
    public String getSummarySelector() { return summarySelector; }
    public void setSummarySelector(String summarySelector) { this.summarySelector = summarySelector; }

    /** 是否启用 */
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    /** 上次运行时间（毫秒） */
    public long getLastRunTime() { return lastRunTime; }
    public void setLastRunTime(long lastRunTime) { this.lastRunTime = lastRunTime; }

    /** 上次运行结果摘要 */
    public String getLastRunSummary() { return lastRunSummary; }
    public void setLastRunSummary(String lastRunSummary) { this.lastRunSummary = lastRunSummary; }

    /** 运行总次数 */
    public int getRunCount() { return runCount; }
    public void setRunCount(int runCount) { this.runCount = runCount; }

    /** 目标 Tab 名称 */
    public String getTargetTab() { return targetTab; }
    public void setTargetTab(String targetTab) { this.targetTab = targetTab; }

    /** 选择器类型：css / xpath / json */
    public String getSelectorType() { return selectorType; }
    public void setSelectorType(String selectorType) { this.selectorType = selectorType; }

    /** 详情页选择器类型（独立于列表页，null 时复用 selectorType） */
    private String detailSelectorType;

    public String getDetailSelectorType() { return detailSelectorType; }
    public void setDetailSelectorType(String detailSelectorType) { this.detailSelectorType = detailSelectorType; }

    /** 自定义请求头（JSON 格式） */
    public String getHeaders() { return headers; }
    public void setHeaders(String headers) { this.headers = headers; }

    /** CSS模式时，选中元素的文本内容是否为JSON，需要进一步用JSON路径解析 */
    public boolean isContentIsJson() { return contentIsJson; }
    public void setContentIsJson(boolean contentIsJson) { this.contentIsJson = contentIsJson; }

    /** CSS+内容为JSON时，JSON中列表数组的路径（如 props.pageProps.data.list） */
    public String getContentJsonArrayPath() { return contentJsonArrayPath; }
    public void setContentJsonArrayPath(String contentJsonArrayPath) { this.contentJsonArrayPath = contentJsonArrayPath; }

    // ========== 详情页选择器 Getter/Setter ==========

    public String getDetailContentSelector() { return detailContentSelector; }
    public void setDetailContentSelector(String detailContentSelector) { this.detailContentSelector = detailContentSelector; }

    public String getDetailTitleSelector() { return detailTitleSelector; }
    public void setDetailTitleSelector(String detailTitleSelector) { this.detailTitleSelector = detailTitleSelector; }

    public String getDetailTimeSelector() { return detailTimeSelector; }
    public void setDetailTimeSelector(String detailTimeSelector) { this.detailTimeSelector = detailTimeSelector; }

    public String getDetailImageSelector() { return detailImageSelector; }
    public void setDetailImageSelector(String detailImageSelector) { this.detailImageSelector = detailImageSelector; }

    /** 详情页视频选择器 */
    public String getDetailVideoSelector() { return detailVideoSelector; }
    public void setDetailVideoSelector(String detailVideoSelector) { this.detailVideoSelector = detailVideoSelector; }

    // ========== 详情页过滤标签 Getter/Setter ==========

    /** 详情页内容过滤选择器，多个 CSS 选择器用逗号分隔 */
    public String getDetailFilterSelectors() { return detailFilterSelectors; }
    public void setDetailFilterSelectors(String detailFilterSelectors) { this.detailFilterSelectors = detailFilterSelectors; }

    // ========== 详情页字符串截取模式 Getter/Setter ==========

    public boolean isDetailExtractEnabled() { return detailExtractEnabled; }
    public void setDetailExtractEnabled(boolean detailExtractEnabled) { this.detailExtractEnabled = detailExtractEnabled; }

    public String getDetailExtractStartDelimiter() { return detailExtractStartDelimiter; }
    public void setDetailExtractStartDelimiter(String s) { this.detailExtractStartDelimiter = s; }

    public String getDetailExtractEndDelimiter() { return detailExtractEndDelimiter; }
    public void setDetailExtractEndDelimiter(String s) { this.detailExtractEndDelimiter = s; }

    // ========== 搜索模式 Getter/Setter ==========

    /** 是否为搜索规则 */
    public boolean isSearchEnabled() { return searchEnabled; }
    public void setSearchEnabled(boolean searchEnabled) { this.searchEnabled = searchEnabled; }

    /** 搜索参数名（如 keyword） */
    public String getSearchParamName() { return searchParamName; }
    public void setSearchParamName(String searchParamName) { this.searchParamName = searchParamName; }

    // ========== 字符串截取模式 Getter/Setter ==========

    /** 是否启用字符串截取 */
    public boolean isExtractEnabled() { return extractEnabled; }
    public void setExtractEnabled(boolean extractEnabled) { this.extractEnabled = extractEnabled; }

    /** 截取开始标记 */
    public String getExtractStartDelimiter() { return extractStartDelimiter; }
    public void setExtractStartDelimiter(String extractStartDelimiter) { this.extractStartDelimiter = extractStartDelimiter; }

    /** 截取结束标记 */
    public String getExtractEndDelimiter() { return extractEndDelimiter; }
    public void setExtractEndDelimiter(String extractEndDelimiter) { this.extractEndDelimiter = extractEndDelimiter; }

    /** 是否启用 Bilibili WBI 签名 */
    public boolean isWbiSignEnabled() { return wbiSignEnabled; }
    public void setWbiSignEnabled(boolean wbiSignEnabled) { this.wbiSignEnabled = wbiSignEnabled; }

    /** 请求间隔（毫秒） */
    public long getRequestDelay() { return requestDelay; }
    public void setRequestDelay(long requestDelay) { this.requestDelay = requestDelay; }

    /** 最大结果数 */
    public int getMaxResults() { return maxResults; }
    public void setMaxResults(int maxResults) { this.maxResults = maxResults; }

    /** 判断是否曾成功运行过 */
    public boolean hasRun() { return runCount > 0; }

    // ========== User-Agent 池 Getter/Setter ==========

    public String getUserAgents() { return userAgents; }
    public void setUserAgents(String userAgents) { this.userAgents = userAgents; }

    // ========== 分页遍历 Getter/Setter ==========

    public boolean isPaginationEnabled() { return paginationEnabled; }
    public void setPaginationEnabled(boolean paginationEnabled) { this.paginationEnabled = paginationEnabled; }

    public String getPaginationParamName() { return paginationParamName; }
    public void setPaginationParamName(String paginationParamName) { this.paginationParamName = paginationParamName; }

    public int getPaginationMaxPages() { return paginationMaxPages; }
    public void setPaginationMaxPages(int paginationMaxPages) { this.paginationMaxPages = paginationMaxPages; }

    public boolean isPaginationDedupByTitle() { return paginationDedupByTitle; }
    public void setPaginationDedupByTitle(boolean v) { this.paginationDedupByTitle = v; }

    // ========== 规则继承 Getter/Setter ==========

    public String getExtendsRuleName() { return extendsRuleName; }
    public void setExtendsRuleName(String extendsRuleName) { this.extendsRuleName = extendsRuleName; }

}
