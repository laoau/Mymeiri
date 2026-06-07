package com.mymeiri.rule.executor;

/**
 * 爬取请求参数封装，替代 execute() 的超长参数列表
 * 使用 Builder 模式构造，所有字段有默认值（null/false/0）
 */
public class CrawlRequest {

    private final String url;
    private final String selectorType;
    private final String itemSelector;
    private final String titleSelector;
    private final String linkSelector;
    private final String imageSelector;
    private final String timeSelector;
    private final String summarySelector;
    private final String headersJson;
    private final boolean contentIsJson;
    private final String contentJsonArrayPath;
    private final String detailSelectorsJson;
    private final boolean extractEnabled;
    private final String extractStartDelimiter;
    private final String extractEndDelimiter;
    private final boolean wbiSignEnabled;
    private final long requestDelay;
    private final int maxResults;
    private final String userAgentsJson;
    private final boolean paginationEnabled;
    private final String paginationParamName;
    private final int paginationMaxPages;
    private final boolean paginationDedupByTitle;

    private CrawlRequest(Builder b) {
        this.url = b.url;
        this.selectorType = b.selectorType;
        this.itemSelector = b.itemSelector;
        this.titleSelector = b.titleSelector;
        this.linkSelector = b.linkSelector;
        this.imageSelector = b.imageSelector;
        this.timeSelector = b.timeSelector;
        this.summarySelector = b.summarySelector;
        this.headersJson = b.headersJson;
        this.contentIsJson = b.contentIsJson;
        this.contentJsonArrayPath = b.contentJsonArrayPath;
        this.detailSelectorsJson = b.detailSelectorsJson;
        this.extractEnabled = b.extractEnabled;
        this.extractStartDelimiter = b.extractStartDelimiter;
        this.extractEndDelimiter = b.extractEndDelimiter;
        this.wbiSignEnabled = b.wbiSignEnabled;
        this.requestDelay = b.requestDelay;
        this.maxResults = b.maxResults;
        this.userAgentsJson = b.userAgentsJson;
        this.paginationEnabled = b.paginationEnabled;
        this.paginationParamName = b.paginationParamName;
        this.paginationMaxPages = b.paginationMaxPages;
        this.paginationDedupByTitle = b.paginationDedupByTitle;
    }

    // ========== Getter ==========

    public String getUrl() { return url; }
    public String getSelectorType() { return selectorType; }
    public String getItemSelector() { return itemSelector; }
    public String getTitleSelector() { return titleSelector; }
    public String getLinkSelector() { return linkSelector; }
    public String getImageSelector() { return imageSelector; }
    public String getTimeSelector() { return timeSelector; }
    public String getSummarySelector() { return summarySelector; }
    public String getHeadersJson() { return headersJson; }
    public boolean isContentIsJson() { return contentIsJson; }
    public String getContentJsonArrayPath() { return contentJsonArrayPath; }
    public String getDetailSelectorsJson() { return detailSelectorsJson; }
    public boolean isExtractEnabled() { return extractEnabled; }
    public String getExtractStartDelimiter() { return extractStartDelimiter; }
    public String getExtractEndDelimiter() { return extractEndDelimiter; }
    public boolean isWbiSignEnabled() { return wbiSignEnabled; }
    public long getRequestDelay() { return requestDelay; }
    public int getMaxResults() { return maxResults; }
    public String getUserAgentsJson() { return userAgentsJson; }
    public boolean isPaginationEnabled() { return paginationEnabled; }
    public String getPaginationParamName() { return paginationParamName; }
    public int getPaginationMaxPages() { return paginationMaxPages; }
    public boolean isPaginationDedupByTitle() { return paginationDedupByTitle; }

    // ========== Builder ==========

    public static class Builder {
        private String url;
        private String selectorType = "css";
        private String itemSelector;
        private String titleSelector;
        private String linkSelector;
        private String imageSelector;
        private String timeSelector;
        private String summarySelector;
        private String headersJson;
        private boolean contentIsJson;
        private String contentJsonArrayPath;
        private String detailSelectorsJson;
        private boolean extractEnabled;
        private String extractStartDelimiter;
        private String extractEndDelimiter;
        private boolean wbiSignEnabled;
        private long requestDelay;
        private int maxResults;
        private String userAgentsJson;
        private boolean paginationEnabled;
        private String paginationParamName;
        private int paginationMaxPages;
        private boolean paginationDedupByTitle;

        public Builder url(String v) { this.url = v; return this; }
        public Builder selectorType(String v) { this.selectorType = v; return this; }
        public Builder itemSelector(String v) { this.itemSelector = v; return this; }
        public Builder titleSelector(String v) { this.titleSelector = v; return this; }
        public Builder linkSelector(String v) { this.linkSelector = v; return this; }
        public Builder imageSelector(String v) { this.imageSelector = v; return this; }
        public Builder timeSelector(String v) { this.timeSelector = v; return this; }
        public Builder summarySelector(String v) { this.summarySelector = v; return this; }
        public Builder headersJson(String v) { this.headersJson = v; return this; }
        public Builder contentIsJson(boolean v) { this.contentIsJson = v; return this; }
        public Builder contentJsonArrayPath(String v) { this.contentJsonArrayPath = v; return this; }
        public Builder detailSelectorsJson(String v) { this.detailSelectorsJson = v; return this; }
        public Builder extractEnabled(boolean v) { this.extractEnabled = v; return this; }
        public Builder extractStartDelimiter(String v) { this.extractStartDelimiter = v; return this; }
        public Builder extractEndDelimiter(String v) { this.extractEndDelimiter = v; return this; }
        public Builder wbiSignEnabled(boolean v) { this.wbiSignEnabled = v; return this; }
        public Builder requestDelay(long v) { this.requestDelay = v; return this; }
        public Builder maxResults(int v) { this.maxResults = v; return this; }
        public Builder userAgentsJson(String v) { this.userAgentsJson = v; return this; }
        public Builder paginationEnabled(boolean v) { this.paginationEnabled = v; return this; }
        public Builder paginationParamName(String v) { this.paginationParamName = v; return this; }
        public Builder paginationMaxPages(int v) { this.paginationMaxPages = v; return this; }
        public Builder paginationDedupByTitle(boolean v) { this.paginationDedupByTitle = v; return this; }

        public CrawlRequest build() { return new CrawlRequest(this); }
    }
}
