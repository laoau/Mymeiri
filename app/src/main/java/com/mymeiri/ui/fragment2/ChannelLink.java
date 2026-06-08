package com.mymeiri.ui.fragment2;

/**
 * 频道链接 + 延迟数据
 * 一个频道可能有多个播放源，每个源一个 ChannelLink
 */
public class ChannelLink {
    private String url;
    /** 延迟（毫秒），-1 表示未测量或不可用 */
    private long latency;

    public ChannelLink() {}

    public ChannelLink(String url, long latency) {
        this.url = url;
        this.latency = latency;
    }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public long getLatency() { return latency; }
    public void setLatency(long latency) { this.latency = latency; }
}
