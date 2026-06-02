package com.mymeiri.util;

import com.mymeiri.util.AppLogger;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 统一网络客户端 - 全局共享的单例 OkHttpClient
 *
 * 所有 HTTP 请求通过此客户端发出，确保：
 * - 共享连接池（减少 TCP 握手开销）
 * - 统一的超时、UA、重试策略
 * - 一处修改全局生效
 */
public class NetworkClient {

    private static final int CONNECT_TIMEOUT = 15;
    private static final int READ_TIMEOUT = 15;
    private static final String DEFAULT_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36";

    private static volatile NetworkClient instance;
    private final OkHttpClient httpClient;

    private NetworkClient() {
        httpClient = new OkHttpClient.Builder()
                .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build();
    }

    // ==================== 单例 ====================

    public static NetworkClient getInstance() {
        if (instance == null) {
            synchronized (NetworkClient.class) {
                if (instance == null) {
                    instance = new NetworkClient();
                }
            }
        }
        return instance;
    }

    /** 获取底层 OkHttpClient（供高级用法） */
    public OkHttpClient getOkHttpClient() {
        return httpClient;
    }

    // ==================== 常用请求 ====================

    /**
     * 发起 GET 请求，返回响应体字符串
     * @param url     目标 URL
     * @param headers 自定义请求头（可为 null），会覆盖默认 User-Agent
     * @throws IOException 网络错误或 HTTP 状态码非 2xx 时抛出
     */
    public String getString(String url, Map<String, String> headers) throws IOException {
        AppLogger.i("NetworkClient", "GET " + url);
        Request.Builder builder = new Request.Builder().url(url);
        // 先设默认 User-Agent，自定义 headers 可以覆盖它（与旧 Jsoup 行为一致）
        builder.header("User-Agent", DEFAULT_UA);
        if (headers != null) {
            for (Map.Entry<String, String> h : headers.entrySet()) {
                builder.header(h.getKey(), h.getValue());
            }
        }

        try (Response response = httpClient.newCall(builder.build()).execute()) {
            if (response.body() == null) {
                throw new IOException("Empty response body");
            }
            // 非 2xx 状态码视为错误（与旧 Jsoup.connect().get() 行为一致）
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code() + " " + response.message()
                        + " for URL: " + url);
            }
            return response.body().string();
        }
    }

    /**
     * 发起 GET 请求，返回 Jsoup Document（用于 HTML 解析）
     * @param url     目标 URL
     * @param headers 自定义请求头（可为 null）
     */
    public Document getDocument(String url, Map<String, String> headers) throws IOException {
        String body = getString(url, headers);
        return Jsoup.parse(body, url);
    }

    /**
     * 发起 HEAD 请求，获取 Content-Type
     * @param url 目标 URL
     * @return Content-Type 字符串，失败返回空字符串
     */
    public String getContentType(String url) {
        Request request = new Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", DEFAULT_UA)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            String ct = response.header("Content-Type");
            return ct != null ? ct.toLowerCase() : "";
        } catch (IOException e) {
            AppLogger.w("NetworkClient", "获取 Content-Type 失败: " + url + " - " + e.getMessage());
            return "";
        }
    }
}
