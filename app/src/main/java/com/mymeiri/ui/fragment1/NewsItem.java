package com.mymeiri.ui.fragment1;

/**
 * 新闻列表数据模型 - 代表一条新闻条目
 * 由爬虫解析 HTML 生成，或作为示例数据硬编码
 */
public class NewsItem {
    /** 新闻标题 */
    private String title;
    /** 图片 URL（可能为空，为空时使用默认占位图） */
    private String imageUrl;
    /** 发布时间 */
    private String time;
    /** 内容摘要 */
    private String summary;
    /** 详情页 URL（用于 WebView 打开原文） */
    private String detailUrl;

    /**
     * 详情页选择器配置（JSON 格式）
     * 由爬虫生成 NewsItem 时从 CrawlRule 复制过来
     * 格式: {"content":".article-body","title":"h1","time":".time","image":".cover img"}
     */
    private String detailSelectors;

    /** 完整构造方法（含详情 URL） */
    public NewsItem(String title, String imageUrl, String time, String summary, String detailUrl) {
        this.title = title;
        this.imageUrl = imageUrl;
        this.time = time;
        this.summary = summary;
        this.detailUrl = detailUrl;
    }

    /** 简略构造方法（详情 URL 为 null） */
    public NewsItem(String title, String imageUrl, String time, String summary) {
        this(title, imageUrl, time, summary, null);
    }

    /** 新闻标题 */
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    /** 图片 URL */
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    /** 发布时间 */
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }
    /** 内容摘要 */
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    /** 详情页 URL */
    public String getDetailUrl() { return detailUrl; }
    /** 设置详情页 URL（爬虫解析后设置） */
    public void setDetailUrl(String detailUrl) { this.detailUrl = detailUrl; }
    /** 获取详情页选择器配置（JSON 格式） */
    public String getDetailSelectors() { return detailSelectors; }
    /** 设置详情页选择器配置 */
    public void setDetailSelectors(String detailSelectors) { this.detailSelectors = detailSelectors; }
}
