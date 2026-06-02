package com.mymeiri.util;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.Toast;

import com.mymeiri.AudioPlayerActivity;
import com.mymeiri.NewsDetailActivity;
import com.mymeiri.rule.executor.CrawlExecutor;
import com.mymeiri.ui.fragment1.NewsItem;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 内容类型检测工具 - 通过 HEAD 请求获取服务器 Content-Type
 * 决定用 AudioPlayerActivity（音视频）还是 NewsDetailActivity（WebView）打开链接
 * 支持详情页规则中的视频选择器：若配置了 video 选择器，则从详情页提取视频地址后播放
 * B站视频：调 API 获取真实 mp4 地址在 App 内播放
 */
public class ContentTypeUtil {

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    /** 常见的流媒体扩展名（走快速判断，无需 HEAD 请求） */
    private static final String[] STREAM_EXTENSIONS = {
            ".m3u8", ".mp3", ".m4a", ".flac", ".wav", ".ogg", ".aac", ".wma",
            ".mp4", ".webm", ".3gp", ".mov", ".avi", ".mkv"
    };

    /** 流媒体 MIME 类型前缀 */
    private static final String[] STREAM_MIME_PREFIXES = {
            "audio/", "video/", "application/vnd.apple.mpegurl",
            "application/x-mpegurl", "application/octet-stream"
    };

    /** 需要跳转系统浏览器的域名列表（不包含 B站，B站走 App 内播放） */
    private static final String[] EXTERNAL_BROWSER_DOMAINS = {
            "youtube.com", "youtu.be",
            "douyin.com",
            "v.qq.com", "iqiyi.com", "youku.com",
            "huya.com", "douyu.com"
    };

    /** 快速判断是否走系统浏览器 */
    private static boolean shouldOpenInBrowser(String url) {
        if (TextUtils.isEmpty(url)) return false;
        String lower = url.toLowerCase();
        for (String domain : EXTERNAL_BROWSER_DOMAINS) {
            if (lower.contains(domain)) return true;
        }
        return false;
    }

    /**
     * 根据 URL 打开对应的 Activity
     * @param context  上下文
     * @param item     新闻条目（含 title 和 detailUrl）
     */
    public static void openUrl(Context context, NewsItem item) {
        String url = item.getDetailUrl();
        String title = item.getTitle();
        if (TextUtils.isEmpty(url)) return;

        String selectorsJson = item.getDetailSelectors();

        // 第 1 优先：用户配置了视频选择器 → 严格按用户规则执行
        if (selectorsJson != null && !selectorsJson.isEmpty()) {
            try {
                JSONObject sel = new JSONObject(selectorsJson);
                String videoSelector = sel.optString("video", "");
                if (!videoSelector.isEmpty()) {
                    String selectorType = sel.optString("detailSelectorType", "");
                    if (selectorType.isEmpty()) {
                        selectorType = sel.optString("selectorType", "css");
                    }
                    String headersJson = sel.optString("headers", null);
                    boolean extractEnabled = sel.optBoolean("extractEnabled", false);
                    String extractStart = sel.optString("extractStart", null);
                    String extractEnd = sel.optString("extractEnd", null);
                    Toast.makeText(context, "正在提取视频地址…", Toast.LENGTH_SHORT).show();
                    extractAndPlay(context, url, title, selectorType, videoSelector, headersJson,
                            extractEnabled, extractStart, extractEnd);
                    return;
                }
            } catch (JSONException ignored) {
            }
        }

        // 第 2 优先：B站特殊处理（仅当没配视频规则时）
        if (url.contains("bilibili.com/video/") || url.contains("b23.tv")) {
            playBilibiliVideo(context, url, title, selectorsJson);
            return;
        }

        // 第 3 优先：SPA 站点走系统浏览器
        if (shouldOpenInBrowser(url)) {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            return;
        }

        // 第 4 优先：流媒体扩展名直接播放
        if (isStreamByExtension(url)) {
            openPlayer(context, url, title);
            return;
        }

        // 兜底：HEAD 请求检测 Content-Type
        Toast.makeText(context, "正在识别链接类型…", Toast.LENGTH_SHORT).show();
        Handler mainHandler = new Handler(Looper.getMainLooper());
        executor.execute(() -> {
            String contentType = getContentType(url);
            mainHandler.post(() -> {
                if (contentType != null && isStreamByMime(contentType)) {
                    openPlayer(context, url, title);
                } else {
                    openDetail(context, url, title, selectorsJson);
                }
            });
        });
    }

    /** B站 App 内播放：调 API 获取真实 mp4 地址（支持 BV 号和 AV 号） */
    private static void playBilibiliVideo(Context context, String url, String title, String selectorsJson) {
        // 第 1 步：获取 BVID（playurl API 只认 bvid 参数）
        String bvid = extractBvid(url);
        String aid = (bvid == null) ? extractAid(url) : null;

        if (bvid == null && aid == null) {
            Toast.makeText(context, "未识别到B站视频ID", Toast.LENGTH_SHORT).show();
            openDetail(context, url, title, selectorsJson);
            return;
        }

        Toast.makeText(context, "正在解析B站视频…", Toast.LENGTH_SHORT).show();
        Handler mainHandler = new Handler(Looper.getMainLooper());

        final String initialBvid = bvid;
        final String initialAid = aid;

        executor.execute(() -> {
            try {
                // 从 detailSelectors 中解析自定义请求头（含 Cookie）
                String headersTmp = null;
                if (selectorsJson != null && !selectorsJson.isEmpty()) {
                    try {
                        JSONObject sel = new JSONObject(selectorsJson);
                        headersTmp = sel.optString("headers", null);
                    } catch (JSONException ignored) {}
                }
                final String headersJson = headersTmp;

                // 统一请求头（带 Referer）
                java.util.Map<String, String> apiHeaders = parseHeaders(headersJson);
                if (apiHeaders == null) apiHeaders = new java.util.HashMap<>();
                if (!apiHeaders.containsKey("Referer")) {
                    apiHeaders.put("Referer", "https://www.bilibili.com/");
                }

                // 第 2 步：获取 BVID + cid
                // 如果有 AID 但没有 BVID，先用 aid 调 view API 获取 BVID
                String finalBvid = initialBvid;
                long cid = 0;

                if (finalBvid != null) {
                    // 已有 BVID，直接获取 cid
                    String viewUrl = "https://api.bilibili.com/x/web-interface/view?bvid=" + finalBvid;
                    String viewResp = NetworkClient.getInstance().getString(viewUrl, apiHeaders);
                    JSONObject viewData = new JSONObject(viewResp);
                    if (viewData.optInt("code") != 0) {
                        mainHandler.post(() -> {
                            Toast.makeText(context, "B站API错误: " + viewData.optString("message"), Toast.LENGTH_SHORT).show();
                            openDetail(context, url, title, selectorsJson);
                        });
                        return;
                    }
                    cid = viewData.getJSONObject("data").optLong("cid", 0);
                } else {
                    // 只有 AID，用 aid 调 view API 获取 BVID 和 cid
                    String viewUrl = "https://api.bilibili.com/x/web-interface/view?aid=" + initialAid;
                    String viewResp = NetworkClient.getInstance().getString(viewUrl, apiHeaders);
                    JSONObject viewData = new JSONObject(viewResp);
                    if (viewData.optInt("code") != 0) {
                        mainHandler.post(() -> {
                            Toast.makeText(context, "B站API错误: " + viewData.optString("message"), Toast.LENGTH_SHORT).show();
                            openDetail(context, url, title, selectorsJson);
                        });
                        return;
                    }
                    JSONObject dataObj = viewData.getJSONObject("data");
                    finalBvid = dataObj.optString("bvid", null);
                    cid = dataObj.optLong("cid", 0);
                    if (finalBvid == null) {
                        mainHandler.post(() -> {
                            Toast.makeText(context, "B站API未返回视频BVID", Toast.LENGTH_SHORT).show();
                            openDetail(context, url, title, selectorsJson);
                        });
                        return;
                    }
                }

                if (cid == 0) {
                    mainHandler.post(() -> {
                        Toast.makeText(context, "未找到视频cid", Toast.LENGTH_SHORT).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                    return;
                }
                final String cidStr = String.valueOf(cid);
                // 确保 finalBvid 在 lambda 中可用
                final String resolvedBvid = finalBvid;

                // 第 3 步：用 bvid 获取播放地址（playurl API 只认 bvid）
                String playUrl = "https://api.bilibili.com/x/player/playurl?bvid=" + resolvedBvid
                        + "&cid=" + cidStr + "&qn=80&platform=html5";
                String playResp = NetworkClient.getInstance().getString(playUrl, apiHeaders);
                JSONObject playData = new JSONObject(playResp);
                int apiCode = playData.optInt("code");
                if (apiCode != 0) {
                    String apiMsg = playData.optString("message", "未知错误");
                    final String errDetail = "错误 " + apiCode + ": " + apiMsg;
                    mainHandler.post(() -> {
                        Toast.makeText(context, "B站播放地址获取失败 (" + errDetail + ")", Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                    return;
                }
                JSONObject dataObj = playData.optJSONObject("data");
                if (dataObj == null) {
                    mainHandler.post(() -> {
                        Toast.makeText(context, "B站API返回数据为空", Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                    return;
                }

                // 获取视频播放地址（支持多种格式）
                String videoUrl = null;

                // 方案1：durl 格式（单 MP4，平台=html5 时返回）
                try {
                    JSONArray durl = dataObj.optJSONArray("durl");
                    if (durl != null && durl.length() > 0) {
                        JSONObject durlItem = durl.getJSONObject(0);
                        videoUrl = durlItem.optString("url", null);
                        if (TextUtils.isEmpty(videoUrl)) {
                            JSONArray backups = durlItem.optJSONArray("backup_url");
                            if (backups != null && backups.length() > 0) {
                                videoUrl = backups.optString(0, null);
                            }
                        }
                    }
                } catch (Exception ignored) {}

                // 方案2：dash 格式（音视频分离）
                if (TextUtils.isEmpty(videoUrl)) {
                    try {
                        JSONObject dash = dataObj.optJSONObject("dash");
                        if (dash != null) {
                            JSONArray videos = dash.optJSONArray("video");
                            if (videos != null && videos.length() > 0) {
                                JSONObject firstVideo = videos.getJSONObject(0);
                                videoUrl = firstVideo.optString("baseUrl", null);
                                if (TextUtils.isEmpty(videoUrl)) {
                                    videoUrl = firstVideo.optString("base_url", null);
                                }
                                if (TextUtils.isEmpty(videoUrl)) {
                                    JSONArray backupUrl = firstVideo.optJSONArray("backup_url");
                                    if (backupUrl != null && backupUrl.length() > 0) {
                                        videoUrl = backupUrl.optString(0, null);
                                    }
                                }
                            }
                        }
                    } catch (Exception ignored) {}
                }

                if (TextUtils.isEmpty(videoUrl)) {
                    mainHandler.post(() -> {
                        Toast.makeText(context, "未找到B站视频地址（API返回无可用链接）", Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                    return;
                }

                final String finalUrl = videoUrl;
                mainHandler.post(() -> openPlayer(context, finalUrl, title, url));

            } catch (Exception e) {
                mainHandler.post(() -> {
                    String errMsg = e.getClass().getSimpleName() + ": " + (e.getMessage() != null ? e.getMessage() : "无详细信息");
                    Toast.makeText(context, "B站视频解析失败: " + errMsg, Toast.LENGTH_LONG).show();
                    openDetail(context, url, title, selectorsJson);
                });
            }
        });
    }

    /** 从 URL 中提取 bvid */
    private static String extractBvid(String url) {
        if (TextUtils.isEmpty(url)) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("BV[a-zA-Z0-9]+").matcher(url);
        return m.find() ? m.group() : null;
    }

    /** 从 URL 中提取 AV 号（去掉 av 前缀，只返回数字） */
    private static String extractAid(String url) {
        if (TextUtils.isEmpty(url)) return null;
        // 匹配 /av 后跟数字，如 /av116571519325404 或 av=116571519325404
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[\\/&?]av(\\d+)").matcher(url);
        return m.find() ? m.group(1) : null;
    }

    /** 解析 JSON 格式的请求头为 Map */
    private static java.util.Map<String, String> parseHeaders(String headersJson) {
        if (headersJson == null || headersJson.trim().isEmpty()) return null;
        try {
            @SuppressWarnings("unchecked")
            java.util.Map<String, String> map = new com.google.gson.Gson()
                    .fromJson(headersJson, java.util.Map.class);
            return map;
        } catch (Exception e) {
            return null;
        }
    }

    /** 使用视频选择器从详情页提取视频地址并播放 */
    private static void extractAndPlay(Context context, String pageUrl,
                                        String title, String selectorType,
                                        String videoSelector,
                                        String headersJson,
                                        boolean extractEnabled,
                                        String extractStart,
                                        String extractEnd) {
        Handler mainHandler = new Handler(Looper.getMainLooper());
        CrawlExecutor.extractField(pageUrl, selectorType, videoSelector, headersJson,
                extractEnabled, extractStart, extractEnd,
                new CrawlExecutor.OnFieldExtracted() {
                    @Override
                    public void onResult(String videoUrl) {
                        mainHandler.post(() -> {
                            if (videoUrl != null && !videoUrl.isEmpty()) {
                                openPlayer(context, videoUrl, title, pageUrl);
                            } else {
                                Toast.makeText(context, "未找到视频地址，以阅读模式打开", Toast.LENGTH_SHORT).show();
                                openDetail(context, pageUrl, title, null);
                            }
                        });
                    }

                    @Override
                    public void onError(String errorMessage) {
                        mainHandler.post(() -> {
                            Toast.makeText(context, "视频提取失败: " + errorMessage, Toast.LENGTH_SHORT).show();
                            openDetail(context, pageUrl, title, null);
                        });
                    }
                });
    }

    /** 打开媒体播放器 */
    private static void openPlayer(Context context, String url, String title) {
        openPlayer(context, url, title, url);
    }

    /** 打开媒体播放器（带 Referer 来源页） */
    private static void openPlayer(Context context, String url, String title, String refererUrl) {
        Intent intent = new Intent(context, AudioPlayerActivity.class);
        intent.putExtra("audio_url", url);
        intent.putExtra("audio_title", title);
        if (refererUrl != null) {
            intent.putExtra("referer_url", refererUrl);
        }
        context.startActivity(intent);
    }

    /** 打开详情页阅读模式 */
    private static void openDetail(Context context, String url, String title, String selectorsJson) {
        Intent intent = new Intent(context, NewsDetailActivity.class);
        intent.putExtra("detail_url", url);
        intent.putExtra("news_title", title);
        if (selectorsJson != null) {
            intent.putExtra("detail_selectors", selectorsJson);
        }
        context.startActivity(intent);
    }

    /** 通过扩展名快速判断是否为流媒体 */
    private static boolean isStreamByExtension(String url) {
        if (TextUtils.isEmpty(url)) return false;
        String lower = url.toLowerCase();
        for (String ext : STREAM_EXTENSIONS) {
            if (lower.contains(ext)) return true;
        }
        return false;
    }

    /** 通过 MIME 类型判断是否为流媒体 */
    private static boolean isStreamByMime(String mimeType) {
        if (TextUtils.isEmpty(mimeType)) return false;
        String lower = mimeType.toLowerCase();
        for (String prefix : STREAM_MIME_PREFIXES) {
            if (lower.startsWith(prefix)) return true;
        }
        return false;
    }

    /**
     * 发送 HEAD 请求获取 Content-Type（使用统一 NetworkClient）
     * @return Content-Type 字符串，失败返回 null
     */
    private static String getContentType(String urlString) {
        String raw = NetworkClient.getInstance().getContentType(urlString);
        if (raw == null || raw.isEmpty()) return null;
        int semicolon = raw.indexOf(';');
        return semicolon > 0 ? raw.substring(0, semicolon).trim() : raw.trim();
    }
}
