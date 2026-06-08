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
import com.mymeiri.rule.executor.VideoSniffer;
import com.mymeiri.ui.fragment1.NewsItem;
import com.mymeiri.util.AppGson;
import com.mymeiri.util.AppLogger;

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

    private static final String TAG = "ContentTypeUtil";

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    /** B站 API 调用的 Cookie（从规则的自定义请求头中提取），含 SESSDATA 才能播放高清 */
    private static String bilibiliCookie = "";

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
        String coverImageUrl = item.getImageUrl();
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
                    extractAndPlay(context, url, title, coverImageUrl, selectorsJson,
                            selectorType, videoSelector, headersJson,
                            extractEnabled, extractStart, extractEnd);
                    return;
                }
            } catch (JSONException e) {
                AppLogger.w(TAG, "解析 detailSelectors JSON 失败", e);
            }
        }

        // 第 2 优先：B站直播
        if (url.contains("live.bilibili.com")) {
            playBilibiliLive(context, url, title, selectorsJson);
            return;
        }

        // 第 3 优先：B站视频特殊处理（仅当没配视频规则时）
        if (url.contains("bilibili.com/video/") || url.contains("b23.tv")) {
            playBilibiliVideo(context, url, title, selectorsJson);
            return;
        }

        // 第 4 优先：SPA 站点走系统浏览器
        if (shouldOpenInBrowser(url)) {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            return;
        }

        // 第 5 优先：流媒体扩展名直接播放
        if (isStreamByExtension(url)) {
            openPlayer(context, url, title, coverImageUrl, url);
            return;
        }

        // 兜底：HEAD 请求检测 Content-Type
        Toast.makeText(context, "正在识别链接类型…", Toast.LENGTH_SHORT).show();
        Handler mainHandler = new Handler(Looper.getMainLooper());
        executor.execute(() -> {
            String contentType = getContentType(url);
            mainHandler.post(() -> {
                if (contentType != null && isStreamByMime(contentType)) {
                    openPlayer(context, url, title, coverImageUrl, url);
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
                    } catch (JSONException e) {
                        AppLogger.w(TAG, "解析 selectorsJson 提取 headers 失败", e);
                    }
                }
                final String headersJson = headersTmp;

                // 统一请求头（带移动版 Referer 和 Cookie）
                java.util.Map<String, String> apiHeaders = parseHeaders(headersJson);
                if (apiHeaders == null) apiHeaders = new java.util.HashMap<>();
                // 从规则自定义请求头中提取 Cookie 并存储，供后续 API 调用使用
                if (apiHeaders.containsKey("Cookie")) {
                    bilibiliCookie = apiHeaders.get("Cookie");
                }
                if (!apiHeaders.containsKey("Referer")) {
                    apiHeaders.put("Referer", "https://m.bilibili.com/");
                }

                // 第 2 步：获取 BVID + cid + 分P列表
                String finalBvid = initialBvid;
                long cid = 0;
                JSONObject viewData = null;

                if (finalBvid != null) {
                    // 已有 BVID，直接获取 cid
                    String viewUrl = "https://api.bilibili.com/x/web-interface/view?bvid=" + finalBvid;
                    String viewResp = NetworkClient.getInstance().getString(viewUrl, apiHeaders);
                    viewData = new JSONObject(viewResp);
                    if (viewData.optInt("code") != 0) {
                        JSONObject errorViewData = viewData;
                        mainHandler.post(() -> {
                            Toast.makeText(context, "B站API错误: " + errorViewData.optString("message"), Toast.LENGTH_SHORT).show();
                            openDetail(context, url, title, selectorsJson);
                        });
                        return;
                    }
                    cid = viewData.getJSONObject("data").optLong("cid", 0);
                } else {
                    // 只有 AID，用 aid 调 view API 获取 BVID 和 cid
                    String viewUrl = "https://api.bilibili.com/x/web-interface/view?aid=" + initialAid;
                    String viewResp = NetworkClient.getInstance().getString(viewUrl, apiHeaders);
                    viewData = new JSONObject(viewResp);
                    if (viewData.optInt("code") != 0) {
                        JSONObject errorViewData = viewData;
                        mainHandler.post(() -> {
                            Toast.makeText(context, "B站API错误: " + errorViewData.optString("message"), Toast.LENGTH_SHORT).show();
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

                // === 分P检测（合集/多集视频） ===
                JSONArray pages = null;
                try {
                    JSONObject d = viewData.getJSONObject("data");
                    pages = d.optJSONArray("pages");
                } catch (Exception e) {
                    AppLogger.w(TAG, "读取 pages 失败", e);
                }

                boolean hasMultiplePages = pages != null && pages.length() > 1;

                // 检查 URL 是否已指定 p 参数（如 ?p=2）
                int pParam = -1;
                try {
                    java.util.regex.Matcher pMatcher = java.util.regex.Pattern.compile("[?&]p=(\\d+)").matcher(url);
                    if (pMatcher.find()) {
                        pParam = Integer.parseInt(pMatcher.group(1));
                    }
                } catch (Exception e) {
                    AppLogger.w(TAG, "解析 p 参数失败", e);
                }
                    // 用户指定了分P → 定位到该分P的 cid
                    for (int i = 0; i < pages.length(); i++) {
                        try {
                            JSONObject page = pages.getJSONObject(i);
                            if (page.optInt("page") == pParam) {
                                cid = page.optLong("cid", cid);
                                break;
                            }
                        } catch (Exception e) {
                            AppLogger.w(TAG, "分P定位失败 index=" + i, e);
                        }
                }

                if (hasMultiplePages) {
                    // 多分P → 构建分P列表 JSON 传给播放页，在播放页内切换
                    String epJson = buildEpisodesJsonString(pages);
                    if (epJson != null) {
                        final String episodesJson = epJson;
                        // 先获取第一集播放地址
                        final String firstVideoUrl = fetchBilibiliPlayUrlSync(finalBvid, cid, headersJson);
                        if (firstVideoUrl != null) {
                            final String bvId = finalBvid;
                            final long firstCid = cid;
                            mainHandler.post(() -> {
                                Intent intent = new Intent(context, AudioPlayerActivity.class);
                                intent.putExtra("audio_url", firstVideoUrl);
                                intent.putExtra("audio_title", title);
                                intent.putExtra("referer_url", url);
                                intent.putExtra("bilibili_bvid", bvId);
                                intent.putExtra("bilibili_first_cid", firstCid);
                                intent.putExtra("bilibili_episodes", episodesJson);
                                context.startActivity(intent);
                            });
                            return;
                        }
                    }
                    // 获取失败：降级到阅读模式
                    mainHandler.post(() -> {
                        Toast.makeText(context, "获取B站视频地址失败", Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                    return;
                }

                // 单集视频：直接获取播放地址
                String singleUrl = fetchBilibiliPlayUrlSync(finalBvid, cid, headersJson);
                if (singleUrl != null) {
                    final String fUrl = singleUrl;
                    mainHandler.post(() -> openPlayer(context, fUrl, title));
                } else {
                    mainHandler.post(() -> {
                        Toast.makeText(context, "获取B站视频地址失败", Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                }

            } catch (Exception e) {
                mainHandler.post(() -> {
                    String errMsg = e.getClass().getSimpleName() + ": " + (e.getMessage() != null ? e.getMessage() : "无详细信息");
                    Toast.makeText(context, "B站视频解析失败: " + errMsg, Toast.LENGTH_LONG).show();
                    openDetail(context, url, title, selectorsJson);
                });
            }
        });
    }

    // ==================== 分P（合集）支持 ====================

    /** 将 pages JSONArray 转为 JSON 字符串供播放页使用 */
    private static String buildEpisodesJsonString(JSONArray pages) {
        try {
            JSONArray result = new JSONArray();
            for (int i = 0; i < pages.length(); i++) {
                JSONObject p = pages.getJSONObject(i);
                JSONObject ep = new JSONObject();
                ep.put("cid", p.optLong("cid", 0));
                ep.put("part", p.optString("part", ""));
                ep.put("page", p.optInt("page", i + 1));
                result.put(ep);
            }
            return result.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 同步获取 B站 playurl（从后台线程调用）
     * @return 视频播放地址，失败返回 null
     */
    public static String fetchBilibiliPlayUrlSync(String bvid, long cid, String headersJson) {
        try {
            java.util.Map<String, String> apiHeaders = parseHeaders(headersJson);
            if (apiHeaders == null) apiHeaders = new java.util.HashMap<>();
            // 如果没有 Cookie，使用之前提取的 Cookie（支持高清播放）
            if (!apiHeaders.containsKey("Cookie") && !bilibiliCookie.isEmpty()) {
                apiHeaders.put("Cookie", bilibiliCookie);
            }
            if (!apiHeaders.containsKey("Referer")) {
                apiHeaders.put("Referer", "https://m.bilibili.com/");
            }

            String playUrl = "https://api.bilibili.com/x/player/playurl?bvid=" + bvid
                    + "&cid=" + cid + "&qn=80&platform=html5";
            String playResp = NetworkClient.getInstance().getString(playUrl, apiHeaders);
            JSONObject playData = new JSONObject(playResp);
            if (playData.optInt("code") != 0) return null;

            JSONObject dataObj = playData.optJSONObject("data");
            if (dataObj == null) return null;

            // 方案1：durl 格式
            String videoUrl = null;
            try {
                JSONArray durl = dataObj.optJSONArray("durl");
                if (durl != null && durl.length() > 0) {
                    JSONObject item = durl.getJSONObject(0);
                    videoUrl = item.optString("url", null);
                    if (TextUtils.isEmpty(videoUrl)) {
                        JSONArray backups = item.optJSONArray("backup_url");
                        if (backups != null && backups.length() > 0) {
                            videoUrl = backups.optString(0, null);
                        }
                    }
                }
            } catch (Exception e) {
                AppLogger.w(TAG, "解析 durl 失败", e);
            }

            // 方案2：dash 格式
            if (TextUtils.isEmpty(videoUrl)) {
                try {
                    JSONObject dash = dataObj.optJSONObject("dash");
                    if (dash != null) {
                        JSONArray videos = dash.optJSONArray("video");
                        if (videos != null && videos.length() > 0) {
                            JSONObject v = videos.getJSONObject(0);
                            videoUrl = v.optString("baseUrl", null);
                            if (TextUtils.isEmpty(videoUrl)) videoUrl = v.optString("base_url", null);
                            if (TextUtils.isEmpty(videoUrl)) {
                                JSONArray bu = v.optJSONArray("backup_url");
                                if (bu != null && bu.length() > 0) videoUrl = bu.optString(0, null);
                            }
                        }
                    }
                } catch (Exception e) {
                    AppLogger.w(TAG, "解析 dash 失败", e);
                }
            }

            return videoUrl;
        } catch (Exception e) {
            AppLogger.w(TAG, "fetchBilibiliPlayUrlSync 失败", e);
            return null;
        }
    }

    /** 从 URL 中提取 bvid */
    private static String extractBvid(String url) {
        if (TextUtils.isEmpty(url)) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("BV[a-zA-Z0-9]+").matcher(url);
        return m.find() ? m.group() : null;
    }

    /**
     * B站直播 App 内播放：调 API 获取流地址
     * playUrl API 返回 flv / hls 流地址，直接传入 AudioPlayerActivity 播放
     */
    private static void playBilibiliLive(Context context, String url, String title, String selectorsJson) {
        String roomId = extractRoomId(url);
        if (roomId == null) {
            Toast.makeText(context, "未识别到直播间ID", Toast.LENGTH_SHORT).show();
            openDetail(context, url, title, selectorsJson);
            return;
        }

        Toast.makeText(context, "正在解析B站直播…", Toast.LENGTH_SHORT).show();
        Handler mainHandler = new Handler(Looper.getMainLooper());

        executor.execute(() -> {
            try {
                java.util.Map<String, String> apiHeaders = new java.util.HashMap<>();
                apiHeaders.put("Referer", "https://live.bilibili.com/");
                apiHeaders.put("User-Agent", "Mozilla/5.0");

                String playApi = "https://api.live.bilibili.com/room/v1/Room/playUrl?room_id="
                        + roomId + "&platform=h5&qn=80";
                String playResp = NetworkClient.getInstance().getString(playApi, apiHeaders);
                JSONObject playData = new JSONObject(playResp);

                if (playData.optInt("code") != 0) {
                    String msg = playData.optString("message", "未知错误");
                    mainHandler.post(() -> {
                        Toast.makeText(context, "B站直播API错误: " + msg, Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                    return;
                }

                JSONObject dataObj = playData.optJSONObject("data");
                if (dataObj == null) {
                    mainHandler.post(() -> {
                        Toast.makeText(context, "B站直播未返回流地址", Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                    return;
                }

                // 解析 durl 数组取第一个流地址
                String liveUrl = null;
                JSONArray durl = dataObj.optJSONArray("durl");
                if (durl != null && durl.length() > 0) {
                    JSONObject item = durl.getJSONObject(0);
                    liveUrl = item.optString("url", null);
                    if (TextUtils.isEmpty(liveUrl)) {
                        JSONArray backups = item.optJSONArray("backup_url");
                        if (backups != null && backups.length() > 0) {
                            liveUrl = backups.optString(0, null);
                        }
                    }
                }

                if (liveUrl != null) {
                    final String fUrl = liveUrl;
                    mainHandler.post(() -> openPlayer(context, fUrl, title));
                } else {
                    mainHandler.post(() -> {
                        Toast.makeText(context, "获取直播流地址失败", Toast.LENGTH_LONG).show();
                        openDetail(context, url, title, selectorsJson);
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    String errMsg = e.getClass().getSimpleName() + ": "
                            + (e.getMessage() != null ? e.getMessage() : "无详细信息");
                    Toast.makeText(context, "B站直播解析失败: " + errMsg, Toast.LENGTH_LONG).show();
                    openDetail(context, url, title, selectorsJson);
                });
            }
        });
    }

    /** 从 B站直播 URL 中提取房间号，如 `https://live.bilibili.com/22725071` → `22725071` */
    private static String extractRoomId(String url) {
        if (TextUtils.isEmpty(url)) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("live\\.bilibili\\.com/(\\d+)").matcher(url);
        return m.find() ? m.group(1) : null;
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
            java.util.Map<String, String> map = AppGson.get()
                    .fromJson(headersJson, java.util.Map.class);
            return map;
        } catch (Exception e) {
            AppLogger.w(TAG, "parseHeaders 失败", e);
            return null;
        }
    }

    /** 使用视频选择器从详情页提取视频地址并播放 */
    private static void extractAndPlay(Context context, String pageUrl,
                                        String title, String coverImageUrl,
                                        String detailSelectorsJson,
                                        String selectorType,
                                        String videoSelector,
                                        String headersJson,
                                        boolean extractEnabled,
                                        String extractStart,
                                        String extractEnd) {
        Handler mainHandler = new Handler(Looper.getMainLooper());

        // 先提取视频地址
        CrawlExecutor.extractField(pageUrl, selectorType, videoSelector, headersJson,
                extractEnabled, extractStart, extractEnd,
                new CrawlExecutor.OnFieldExtracted() {
                    @Override
                    public void onResult(String videoUrl) {
                        if (videoUrl != null && !videoUrl.isEmpty()) {
                            // 如果还没封面，尝试从详情页提取
                            String finalCover = coverImageUrl;
                            if ((finalCover == null || finalCover.isEmpty()) && detailSelectorsJson != null) {
                                try {
                                    JSONObject sel = new JSONObject(detailSelectorsJson);
                                    String coverSelector = sel.optString("cover", "");
                                    if (!coverSelector.isEmpty()) {
                                        String coverType = sel.optString("detailSelectorType", selectorType);
                                        boolean coverExtractEnabled = sel.optBoolean("extractEnabled", false);
                                        String coverExtractStart = sel.optString("extractStart", null);
                                        String coverExtractEnd = sel.optString("extractEnd", null);
                                        String coverHeaders = sel.optString("headers", headersJson);
                                        final String fc = finalCover;
                                        CrawlExecutor.extractField(pageUrl, coverType, coverSelector, coverHeaders,
                                                coverExtractEnabled, coverExtractStart, coverExtractEnd,
                                                new CrawlExecutor.OnFieldExtracted() {
                                                    @Override
                                                    public void onResult(String extractedCover) {
                                                        String resultCover = (extractedCover != null && !extractedCover.isEmpty())
                                                                ? extractedCover : fc;
                                                        mainHandler.post(() ->
                                                                openPlayer(context, videoUrl, title, resultCover, pageUrl));
                                                    }
                                                    @Override
                                                    public void onError(String errorMessage) {
                                                        mainHandler.post(() ->
                                                                openPlayer(context, videoUrl, title, fc, pageUrl));
                                                    }
                                                });
                                        return;
                                    }
                                } catch (JSONException ignored) {}
                            }
                            mainHandler.post(() ->
                                    openPlayer(context, videoUrl, title, finalCover, pageUrl));
                        } else {
                            mainHandler.post(() ->
                                    trySniffVideo(context, pageUrl, title, coverImageUrl));
                        }
                    }

                    @Override
                    public void onError(String errorMessage) {
                        mainHandler.post(() -> {
                            Toast.makeText(context, "选择器提取失败，尝试嗅探…", Toast.LENGTH_SHORT).show();
                            trySniffVideo(context, pageUrl, title, coverImageUrl);
                        });
                    }
                });
    }

    /** 使用 WebView 嗅探视频地址，失败则打开阅读模式 */
    private static void trySniffVideo(Context context, String pageUrl, String title, String coverImageUrl) {
        VideoSniffer.sniff(context, pageUrl, new VideoSniffer.Callback() {
            @Override
            public void onVideoFound(String videoUrl) {
                AppLogger.i(TAG, "嗅探到视频: " + videoUrl);
                openPlayer(context, videoUrl, title, coverImageUrl, pageUrl);
            }

            @Override
            public void onError(String error) {
                AppLogger.w(TAG, "嗅探失败: " + error);
                Toast.makeText(context, "未找到视频地址，以阅读模式打开", Toast.LENGTH_SHORT).show();
                openDetail(context, pageUrl, title, null);
            }
        });
    }

    /** 打开媒体播放器（简版，不带封面和 Referer） */
    private static void openPlayer(Context context, String url, String title) {
        openPlayer(context, url, title, null, url);
    }

    /** 打开媒体播放器 */
    private static void openPlayer(Context context, String url, String title, String coverImageUrl, String refererUrl) {
        Intent intent = new Intent(context, AudioPlayerActivity.class);
        intent.putExtra("audio_url", url);
        intent.putExtra("audio_title", title);
        intent.putExtra("cover_image_url", coverImageUrl);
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
