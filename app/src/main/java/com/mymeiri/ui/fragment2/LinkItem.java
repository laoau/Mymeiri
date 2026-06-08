package com.mymeiri.ui.fragment2;

import java.util.List;

/**
 * 书签链接数据类
 * 用户手动添加的自定义链接，包含标题和 URL
 * 支持多源（一个频道多个播放链接），自动按延迟排序
 */
public class LinkItem {
    private String title;
    /** 当前选中的最优链接（延迟最低的） */
    private String url;
    /** 所有播放源列表，按延迟升序排列（最快在前） */
    private List<ChannelLink> allUrls;

    public LinkItem() {}

    public LinkItem(String title, String url) {
        this.title = title;
        this.url = url;
    }

    public LinkItem(String title, String url, List<ChannelLink> allUrls) {
        this.title = title;
        this.url = url;
        this.allUrls = allUrls;
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public List<ChannelLink> getAllUrls() { return allUrls; }
    public void setAllUrls(List<ChannelLink> allUrls) { this.allUrls = allUrls; }

    /** 是否有多个播放源 */
    public boolean hasMultipleUrls() {
        return allUrls != null && allUrls.size() > 1;
    }

    /** 获取源数量 */
    public int getUrlCount() {
        return allUrls != null ? allUrls.size() : 1;
    }

    /** 获取当前主链接的延迟，-1 表示未测量 */
    public long getPrimaryLatency() {
        if (allUrls != null && !allUrls.isEmpty()) {
            return allUrls.get(0).getLatency();
        }
        return -1;
    }
}
