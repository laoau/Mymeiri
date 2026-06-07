package com.mymeiri.rule.executor;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.mymeiri.util.AppLogger;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 视频嗅探引擎 — 通过 WebView 加载页面，注入 JS 提取视频地址。
 *
 * 现代网站的视频数据通常藏在 JavaScript 变量中（如 allData、__NUXT__ 等），
 * 无法用 shouldInterceptRequest 拦截。本引擎在页面加载完成后注入 JS，
 * 扫描页面中的 JS 变量和 DOM 元素查找视频地址。
 *
 * 使用方式（必须在主线程调用）：
 *   VideoSniffer.sniff(context, url, callback);
 */
public class VideoSniffer {

    private static final String TAG = "VideoSniffer";
    private static final long TIMEOUT_MS = 15_000;

    public interface Callback {
        void onVideoFound(String videoUrl);
        void onError(String error);
    }

    /**
     * 开始视频嗅探（必须在主线程调用）
     */
    public static void sniff(Context context, String url, Callback callback) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            AppLogger.e(TAG, "sniff() 必须在主线程调用");
            callback.onError("VideoSniffer 必须在主线程调用");
            return;
        }
        new SniffTask(context.getApplicationContext(), url, callback).start();
    }

    // ==================== 内部任务 ====================

    private static class SniffTask {

        private final Context context;
        private final String targetUrl;
        private final Callback callback;
        private final Handler mainHandler;
        private final AtomicBoolean finished = new AtomicBoolean(false);

        private WebView webView;

        SniffTask(Context context, String url, Callback callback) {
            this.context = context;
            this.targetUrl = url;
            this.callback = callback;
            this.mainHandler = new Handler(Looper.getMainLooper());
        }

        void start() {
            AppLogger.i(TAG, "开始嗅探: " + targetUrl);
            try {
                webView = new WebView(context);
                webView.setVisibility(View.GONE);
                webView.setLayoutParams(new ViewGroup.LayoutParams(1, 1));

                webView.getSettings().setJavaScriptEnabled(true);
                webView.getSettings().setDomStorageEnabled(true);
                webView.getSettings().setBlockNetworkImage(true);  // 不加载图片省流量
                webView.getSettings().setAllowFileAccess(false);
                webView.getSettings().setLoadWithOverviewMode(true);
                webView.getSettings().setUseWideViewPort(true);

                // 注册 JS 回调接口
                webView.addJavascriptInterface(new JsBridge(), "VideoSnifferBridge");

                webView.setWebViewClient(new WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        AppLogger.i(TAG, "页面加载完成，注入嗅探脚本");
                        // 延迟 500ms 等页面 JS 初始化完
                        mainHandler.postDelayed(() -> {
                            if (!finished.get()) {
                                injectSniffScript(view);
                                // 再等 3 秒让 JS 执行 + 发回结果
                                mainHandler.postDelayed(() -> finishIfNeeded(), 3000);
                            }
                        }, 500);
                    }
                });

                // 超时兜底
                mainHandler.postDelayed(() -> {
                    if (!finished.get()) {
                        AppLogger.w(TAG, "嗅探超时");
                        finishIfNeeded();
                    }
                }, TIMEOUT_MS);

                webView.loadUrl(targetUrl);

            } catch (Exception e) {
                AppLogger.e(TAG, "启动嗅探失败", e);
                callback.onError("嗅探失败: " + e.getMessage());
                cleanup();
            }
        }

        /** 注入 JS 嗅探脚本 */
        @SuppressLint("AddJavascriptInterface")
        private void injectSniffScript(WebView view) {
            String js =
                "(function() {" +
                "  var results = [];" +
                "  function add(url) {" +
                "    if (url && url.startsWith('http') && results.indexOf(url) < 0) results.push(url);" +
                "  }" +
                "  function findInObj(obj, depth) {" +
                "    if (!obj || depth > 5 || typeof obj !== 'object') return;" +
                "    try {" +
                "      var str = JSON.stringify(obj);" +
                "      var matches = str.match(/\"(https?:[^\"]+\\.(mp4|m3u8|flv|webm)(\\?[^\"]*)?)\"/gi);" +
                "      if (matches) matches.forEach(function(m) { add(JSON.parse(m)); });" +
                "    } catch(e){}" +
                "  }" +
                "  // 1. 扫常见的 JS 全局变量" +
                "  var varNames = ['allData', '__NUXT__', '__INITIAL_STATE__', '__NEXT_DATA__'," +
                "    'pageData', 'articleData', 'videoData', 'videoInfo', 'vodData', 'pageInfo'," +
                "    'initialState', 'data', 'contentData', 'docData'];" +
                "  for (var i=0; i<varNames.length; i++) {" +
                "    if (window[varNames[i]]) findInObj(window[varNames[i]], 0);" +
                "  }" +
                "  // 2. 扫 script 标签内容" +
                "  var scripts = document.getElementsByTagName('script');" +
                "  for (var i=0; i<scripts.length; i++) {" +
                "    if (scripts[i].src) continue;" +
                "    var text = scripts[i].textContent;" +
                "    if (!text) continue;" +
                "    var ms = text.match(/\"(https?:[^\"]+\\.(mp4|m3u8|flv)(\\?[^\"]*)?)\"/gi);" +
                "    if (ms) ms.forEach(function(m) { try { add(JSON.parse(m)); } catch(e){} });" +
                "  }" +
                "  // 3. 扫 DOM 中的 video/audio 标签" +
                "  var mediaTags = document.querySelectorAll('video, audio, [data-url*=.mp4], [src*=.mp4]');" +
                "  for (var i=0; i<mediaTags.length; i++) {" +
                "    var el = mediaTags[i];" +
                "    add(el.src || el.currentSrc || el.getAttribute('src') || el.getAttribute('data-url'));" +
                "    var sources = el.querySelectorAll('source');" +
                "    for (var j=0; j<sources.length; j++) add(sources[j].src);" +
                "  }" +
                "  // 4. 扫 iframe src" +
                "  var iframes = document.querySelectorAll('iframe[src*=video], iframe[src*=player], iframe[src*=tv]');" +
                "  for (var i=0; i<iframes.length; i++) add(iframes[i].src);" +
                "  // 发回结果" +
                "  if (results.length > 0) {" +
                "    VideoSnifferBridge.onResult(results.join('|||'));" +
                "  } else {" +
                "    VideoSnifferBridge.onResult('');" +
                "  }" +
                "})();";

            view.evaluateJavascript(js, null);
        }

        /** JS 回调桥接 */
        private class JsBridge {
            @JavascriptInterface
            public void onResult(String result) {
                if (finished.get()) return;
                AppLogger.i(TAG, "JS 返回结果: " + (result != null ? result.substring(0, Math.min(100, result.length())) : "null"));
                if (!TextUtils.isEmpty(result)) {
                    String[] urls = result.split("\\|\\|\\|");
                    String best = pickBest(urls);
                    if (best != null) {
                        markFinished();
                        AppLogger.i(TAG, "嗅探成功: " + best);
                        callback.onVideoFound(best);
                        return;
                    }
                }
                // JS 没找到，尝试 shouldInterceptRequest 收集的（如果有）
                mainHandler.post(() -> finishIfNeeded());
            }
        }

        private void finishIfNeeded() {
            if (finished.get()) return;
            markFinished();
            AppLogger.w(TAG, "未嗅探到视频");
            callback.onError("未嗅探到视频资源");
        }

        private void markFinished() {
            finished.set(true);
            cleanup();
        }

        /** 从 URL 列表选最优 */
        private String pickBest(String[] urls) {
            String mp4 = null, m3u8 = null, other = null;
            for (String url : urls) {
                if (url == null) continue;
                String u = url.trim();
                if (u.isEmpty()) continue;
                if (u.contains(".mp4")) {
                    if (mp4 == null || u.length() < mp4.length()) mp4 = u;
                } else if (u.contains(".m3u8")) {
                    m3u8 = u;
                } else {
                    other = u;
                }
            }
            return mp4 != null ? mp4 : (m3u8 != null ? m3u8 : other);
        }

        private void cleanup() {
            mainHandler.removeCallbacksAndMessages(null);
            if (webView != null) {
                try {
                    webView.stopLoading();
                    webView.removeAllViews();
                    webView.destroy();
                } catch (Exception e) {
                    AppLogger.w(TAG, "WebView 清理异常", e);
                }
                webView = null;
            }
        }
    }
}
