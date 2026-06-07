package com.mymeiri.rule.executor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mymeiri.ui.fragment1.NewsItem;
import com.mymeiri.util.AppLogger;
import com.mymeiri.util.ArticleCleaner;
import com.mymeiri.util.AppGson;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.w3c.dom.NodeList;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;

/**
 * 爬虫执行器 - 支持 CSS、XPath 和 JSON 三种选择器
 * CSS/XPath: 解析 HTML 网页，使用 Jsoup 库
 * JSON: 解析 JSON 接口响应，使用 Gson 库，点号路径导航（支持多层嵌套）
 * 核心流程：fetchDocument / fetchRawText（抓取）-> parse / parseByJson（解析）-> 回调
 */
public class CrawlExecutor {

    private static final String TAG = "CrawlExecutor";

    /** 共享线程池，避免每次爬取都创建新线程 */
    private static final ExecutorService executor = Executors.newCachedThreadPool();

    /**
     * 爬取结果回调
     */
    public interface Callback {
        /** 爬取成功，返回解析出的新闻列表 */
        void onSuccess(List<NewsItem> items);
        /** 爬取失败，返回错误信息 */
        void onError(String errorMessage);
    }

    /**
     * 详情页提取结果回调
     */
    public interface CallbackDetail {
        /** 提取成功，返回纯净 HTML */
        void onSuccess(String cleanHtml);
        /** 提取失败，返回错误信息 */
        void onError(String errorMessage);
    }

    /**
     * 执行爬取（正式运行）
     * @param selectorType "css" / "xpath" / "json"
     * @param contentIsJson CSS模式下，选中元素的文本内容是否为JSON（为true时字段用JSON路径解析）
     * @param headersJson 自定义请求头（JSON 格式字符串），可以为 null
     * @param detailSelectorsJson 详情页选择器配置（JSON 字符串），可以为 null
     * 在新线程中执行，通过 Callback 回调返回结果
     */
    public static void execute(String url, String selectorType,
                                String itemSelector, String titleSelector,
                                String linkSelector, String imageSelector,
                                String timeSelector, String summarySelector,
                                String headersJson, boolean contentIsJson,
                                String contentJsonArrayPath,
                                String detailSelectorsJson,
                                boolean extractEnabled,
                                String extractStartDelimiter,
                                String extractEndDelimiter,
                                boolean wbiSignEnabled,
                                long requestDelay,
                                int maxResults,
                                Callback callback) {
        final String preSignUrl = url;
        executor.submit(() -> {
            final String targetUrl = wbiSignEnabled ? WbiSigner.sign(preSignUrl) : preSignUrl;
            try {
                // 请求间隔（防反爬）
                if (requestDelay > 0) {
                    try { Thread.sleep(requestDelay); } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        AppLogger.w(TAG, "请求延迟被中断");
                    }
                }

                List<NewsItem> result;

                // ===== 字符串截取模式：从原始源码中截取开始~结束之间的内容作为 JSON 解析 =====
                if (extractEnabled && extractStartDelimiter != null && !extractStartDelimiter.isEmpty()
                        && extractEndDelimiter != null && !extractEndDelimiter.isEmpty()) {
                    String rawBody = fetchRawText(targetUrl, headersJson);
                    String extracted = extractBetween(rawBody, extractStartDelimiter, extractEndDelimiter);
                    if (extracted == null || extracted.isEmpty()) {
                        callback.onError("未找到标记 \"" + extractStartDelimiter + "\" 和 \"" + extractEndDelimiter + "\" 之间的内容");
                        return;
                    }
                    result = parseByJson(extracted, targetUrl,
                            itemSelector, titleSelector, linkSelector,
                            imageSelector, timeSelector, summarySelector);
                }
                else if ("json".equalsIgnoreCase(selectorType)) {
                    // JSON 模式：获取原始响应体，用 JSON 路径解析
                    String rawBody = fetchRawText(targetUrl, headersJson);
                    result = parseByJson(rawBody, targetUrl,
                            itemSelector, titleSelector, linkSelector,
                            imageSelector, timeSelector, summarySelector);
                } else if (contentIsJson && "css".equalsIgnoreCase(selectorType)) {
                    // CSS+JSON 混合模式：CSS 选元素取其 text() 作为 JSON 解析
                    String rawBody = fetchRawText(targetUrl, headersJson);
                    result = parseByCssThenJson(rawBody, targetUrl,
                            itemSelector, titleSelector, linkSelector,
                            imageSelector, timeSelector, summarySelector,
                            contentJsonArrayPath);
                } else {
                    // CSS / XPath 模式：解析 HTML
                    Document doc = fetchDocument(targetUrl, headersJson);
                    result = parse(doc, selectorType,
                            itemSelector, titleSelector, linkSelector,
                            imageSelector, timeSelector, summarySelector);
                }
                // 设置详情页选择器配置
                if (detailSelectorsJson != null && !detailSelectorsJson.isEmpty()) {
                    for (NewsItem item : result) {
                        item.setDetailSelectors(detailSelectorsJson);
                    }
                }
                // 限制最大结果数
                if (maxResults > 0 && result.size() > maxResults) {
                    result = new ArrayList<>(result.subList(0, maxResults));
                }
                dispatchResult(result, callback);
            } catch (Exception e) {
                String errorDetail = e.getClass().getSimpleName() + ": " +
                        (e.getMessage() != null ? e.getMessage() : "(无错误信息)");
                AppLogger.e(TAG, "execute() 抓取失败: " + errorDetail, e);
                callback.onError("抓取失败: " + errorDetail);
            }
        });
    }

    /** 判断结果是否为空，分发到 onSuccess / onError */
    private static void dispatchResult(List<NewsItem> result, Callback callback) {
        if (result.isEmpty()) {
            callback.onError("未抓取到任何内容，请检查选择器是否正确");
        } else {
            callback.onSuccess(result);
        }
    }

    // ================== 调试方法（不保存结果，仅预览） ==================

    /**
     * 调试回调
     */
    public interface DebugCallback {
        void onResult(List<NewsItem> previewItems);
        void onError(String errorMessage);
        /** 返回原始响应体（用于查看服务器返回的原始内容） */
        void onRawResponse(String rawBody);
    }

    /**
     * 调试模式：完整执行爬取逻辑，返回全部 NewsItem 供预览验证
     * 和 execute() 区别仅在于不保存、不更新状态，仅展示结果
     */
    public static void debug(String url, String selectorType,
                              String itemSelector, String titleSelector,
                              String linkSelector, String imageSelector,
                              String timeSelector, String summarySelector,
                              String headersJson, boolean contentIsJson,
                              String contentJsonArrayPath,
                              boolean extractEnabled,
                              String extractStartDelimiter,
                              String extractEndDelimiter,
                              boolean wbiSignEnabled,
                              int maxResults,
                              DebugCallback callback) {
        final String preSignUrl = url;
        executor.submit(() -> {
            final String targetUrl = wbiSignEnabled ? WbiSigner.sign(preSignUrl) : preSignUrl;
            try {
                String rawBody = null;

                // ===== 字符串截取模式 =====
                if (extractEnabled && extractStartDelimiter != null && !extractStartDelimiter.isEmpty()
                        && extractEndDelimiter != null && !extractEndDelimiter.isEmpty()) {
                    rawBody = fetchRawText(targetUrl, headersJson);
                    String extracted = extractBetween(rawBody, extractStartDelimiter, extractEndDelimiter);
                    if (extracted == null || extracted.isEmpty()) {
                        callback.onError("未找到标记 \"" + extractStartDelimiter + "\" 和 \"" + extractEndDelimiter + "\" 之间的内容");
                        return;
                    }
                    List<NewsItem> result;
                    if ("json".equalsIgnoreCase(selectorType)) {
                        result = parseByJson(extracted, targetUrl,
                                itemSelector, titleSelector, linkSelector,
                                imageSelector, timeSelector, summarySelector);
                    } else {
                        Document extractedDoc = Jsoup.parse(extracted, targetUrl);
                        result = parse(extractedDoc, selectorType,
                                itemSelector, titleSelector, linkSelector,
                                imageSelector, timeSelector, summarySelector);
                    }
                    callback.onRawResponse(rawBody);
                    dispatchDebugResult(result, callback);
                }
                else if ("json".equalsIgnoreCase(selectorType)) {
                    rawBody = fetchRawText(targetUrl, headersJson);
                    List<NewsItem> result = parseByJson(rawBody, targetUrl,
                            itemSelector, titleSelector, linkSelector,
                            imageSelector, timeSelector, summarySelector);
                    callback.onRawResponse(rawBody);
                    dispatchDebugResult(result, callback);
                } else if (contentIsJson && "css".equalsIgnoreCase(selectorType)) {
                    rawBody = fetchRawText(targetUrl, headersJson);
                    List<NewsItem> result = parseByCssThenJson(rawBody, targetUrl,
                            itemSelector, titleSelector, linkSelector,
                            imageSelector, timeSelector, summarySelector,
                            contentJsonArrayPath);
                    callback.onRawResponse(rawBody);
                    dispatchDebugResult(result, callback);
                } else {
                    Document doc = fetchDocument(targetUrl, headersJson);
                    rawBody = doc.outerHtml();
                    List<NewsItem> result = parse(doc, selectorType,
                            itemSelector, titleSelector, linkSelector,
                            imageSelector, timeSelector, summarySelector);
                    callback.onRawResponse(rawBody);
                    if (maxResults > 0 && result.size() > maxResults) {
                        result = new ArrayList<>(result.subList(0, maxResults));
                    }
                    dispatchDebugResult(result, callback);
                }
            } catch (Exception e) {
                String errorDetail = e.getClass().getSimpleName() + ": " +
                        (e.getMessage() != null ? e.getMessage() : "(无错误信息)");
                AppLogger.e(TAG, "debugExecute() 调试失败: " + errorDetail, e);
                callback.onError("调试失败: " + errorDetail);
            }
        });
    }

    /** 判断调试结果是否为空，分发到 onResult / onError */
    private static void dispatchDebugResult(List<NewsItem> result, DebugCallback callback) {
        if (result.isEmpty()) {
            callback.onError("未匹配到任何内容，请检查选择器");
        } else {
            callback.onResult(result);
        }
    }

    // ================== 公共解析逻辑 ==================

    /**
     * 将 JSON 格式的请求头字符串解析为 Map
     * 请求头格式：{"Key1":"Value1", "Key2":"Value2"}
     */
    static Map<String, String> parseHeaders(String headersJson) {
        if (headersJson == null || headersJson.trim().isEmpty()) {
            return null;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, String> headersMap = AppGson.get()
                    .fromJson(headersJson, Map.class);
            return headersMap;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 抓取网页：使用 Jsoup 建立 HTTP 连接
     * 如果传入了自定义请求头（JSON 格式），则逐条设置到连接中
     */
    private static Document fetchDocument(String url, String headersJson) throws Exception {
        org.jsoup.Connection conn = Jsoup.connect(url)
                .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .timeout(15000);
        applyHeaders(conn, headersJson);
        return conn.get();
    }

    /**
     * 抓取原始响应体（用于 JSON 模式）
     */
    private static String fetchRawText(String url, String headersJson) throws Exception {
        org.jsoup.Connection conn = Jsoup.connect(url)
                .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .timeout(15000)
                .ignoreContentType(true);
        applyHeaders(conn, headersJson);
        return conn.execute().body();
    }

    /** 将 JSON 格式的自定义请求头设置到 Jsoup 连接中 */
    private static void applyHeaders(org.jsoup.Connection conn, String headersJson) {
        if (headersJson != null && !headersJson.trim().isEmpty()) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, String> headersMap = AppGson.get()
                        .fromJson(headersJson, Map.class);
                if (headersMap != null) {
                    for (Map.Entry<String, String> entry : headersMap.entrySet()) {
                        conn.header(entry.getKey(), entry.getValue());
                    }
                }
            } catch (Exception e) {
                AppLogger.w(TAG, "解析请求头 JSON 失败", e);
            }
        }
    }

    static List<NewsItem> parse(Document doc, String selectorType,
                                String itemSelector, String titleSelector,
                                String linkSelector, String imageSelector,
                                String timeSelector, String summarySelector) throws Exception {
        if ("xpath".equalsIgnoreCase(selectorType)) {
            return parseByXpath(doc, doc.baseUri(), itemSelector, titleSelector,
                    linkSelector, imageSelector, timeSelector, summarySelector);
        } else {
            return parseByCss(doc, itemSelector, titleSelector,
                    linkSelector, imageSelector, timeSelector, summarySelector);
        }
    }

    // ================== CSS 解析 ==================

    /**
     * 解析 "selector@@attribute" 格式
     * 例如 "a@@data-url" → selector="a", attribute="data-url"
     * 例如 "h2.title"   → selector="h2.title", attribute=""（默认 text）
     * 例如 "img@@html"   → selector="img", attribute="html"（取 innerHTML）
     */
    static String[] parseSelectorAttr(String input) {
        if (input == null || input.isEmpty()) return new String[]{"", ""};
        int idx = input.indexOf("@@");
        if (idx > 0) {
            return new String[]{input.substring(0, idx), input.substring(idx + 2)};
        }
        return new String[]{input, ""};
    }

    /**
     * 从 Elements 中按 mode 提取值
     * @param matched Jsoup 选中的元素集合
     * @param mode "" 表示 text(), "html" 表示 html(), 否则作为属性名
     * @param baseUri 用于解析 abs: 属性
     */
    static String extractCssValue(Elements matched, String mode, String baseUri) {
        if (matched.isEmpty()) return "";
        if ("html".equalsIgnoreCase(mode)) {
            return matched.html();
        } else if (mode != null && !mode.isEmpty()) {
            // 自定义属性提取
            if (baseUri != null) {
                String abs = matched.attr("abs:" + mode);
                if (!abs.isEmpty()) return abs;
            }
            return matched.attr(mode);
        } else {
            return matched.text();
        }
    }

    /**
     * CSS 多字段拼接提取：支持 || 语法，在每个列表项内按 selector@@attr 提取后合并
     * 例如 ".title||.subtitle"          → 两个选择器的 text() 空格拼接
     * 例如 ".time||-||.date"           → 中间加自定义分隔符
     * 例如 ".title@@html||.subtitle"   → 第一个取 innerHTML，第二个取 text()
     */
    static String extractCssMulti(Element item, String input, String baseUri) {
        if (input == null || input.isEmpty()) return "";
        if (!input.contains("||")) {
            String[] parts = parseSelectorAttr(input);
            return extractCssValue(item.select(parts[0]), parts[1], baseUri);
        }
        String[] segments = input.split("\\|\\|", -1);
        StringBuilder sb = new StringBuilder();
        if (segments.length % 2 == 0) {
            // 偶数个段：全部是选择器，空格连接
            for (int i = 0; i < segments.length; i++) {
                String[] parts = parseSelectorAttr(segments[i].trim());
                String val = extractCssValue(item.select(parts[0]), parts[1], baseUri);
                if (val.isEmpty()) return "";
                if (i > 0) sb.append(" ");
                sb.append(val);
            }
        } else {
            // 奇数个段：偶数位是选择器，奇数位是字面分隔符
            for (int i = 0; i < segments.length; i++) {
                if (i % 2 == 0) {
                    String[] parts = parseSelectorAttr(segments[i].trim());
                    String val = extractCssValue(item.select(parts[0]), parts[1], baseUri);
                    if (val.isEmpty()) return "";
                    sb.append(val);
                } else {
                    sb.append(segments[i]);
                }
            }
        }
        return sb.toString();
    }

    /**
     * CSS 选择器解析
     * 流程：doc.select(itemSelector) 选取所有列表项 ->
     *       对每一项 select(子选择器) 提取标题、链接、图片、时间、摘要
     *
     * 支持 @@attr 语法：
     *   a@@href         → 提取 href 属性
     *   a@@data-url     → 提取 data-url 属性
     *   img@@data-src   → 提取 data-src 属性（懒加载图片）
     *   h2.title@@html  → 提取 innerHTML
     *   h2.title        → 提取 text（默认）
     */
    static List<NewsItem> parseByCss(Document doc, String itemSelector,
                                              String titleSelector, String linkSelector,
                                              String imageSelector, String timeSelector,
                                              String summarySelector) {
        Elements items = doc.select(itemSelector);
        List<NewsItem> result = new ArrayList<>();
        String baseUri = doc.baseUri();

        for (Element item : items) {
            // --- 标题 ---
            String title = extractCssMulti(item, titleSelector, null);

            // --- 链接 ---
            String link = "";
            if (linkSelector != null && linkSelector.contains("||")) {
                // 多字段链接拼接（如 a@@href||-||span@@data-url）
                StringBuilder linkSb = new StringBuilder();
                String[] linkSegs = linkSelector.split("\\|\\|", -1);
                for (int i = 0; i < linkSegs.length; i++) {
                    if (i % 2 == 0) {
                        String[] parts = parseSelectorAttr(linkSegs[i].trim());
                        Elements els = item.select(parts[0]);
                        String val;
                        if ("html".equalsIgnoreCase(parts[1])) {
                            val = els.html();
                        } else if (parts[1] != null && !parts[1].isEmpty()) {
                            val = els.attr("abs:" + parts[1]);
                            if (val.isEmpty()) val = els.attr(parts[1]);
                        } else {
                            val = els.attr("abs:href");
                            if (val.isEmpty()) val = els.attr("href");
                        }
                        if (val.isEmpty()) { link = ""; break; }
                        linkSb.append(val);
                    } else {
                        linkSb.append(linkSegs[i]);
                    }
                }
                link = linkSb.length() > 0 ? linkSb.toString() : "";
            } else {
                String[] linkParts = parseSelectorAttr(linkSelector);
                Elements linkEls = item.select(linkParts[0]);
                if ("html".equalsIgnoreCase(linkParts[1])) {
                    link = linkEls.html();
                } else if (linkParts[1] != null && !linkParts[1].isEmpty()) {
                    link = linkEls.attr("abs:" + linkParts[1]);
                    if (link.isEmpty()) link = linkEls.attr(linkParts[1]);
                } else {
                    link = linkEls.attr("abs:href");
                    if (link.isEmpty()) link = linkEls.attr("href");
                }
            }
            link = resolveUrl(baseUri, link);

            // --- 图片 ---
            String image = "";
            if (imageSelector != null && !imageSelector.isEmpty()) {
                if (imageSelector.contains("||")) {
                    StringBuilder imgSb = new StringBuilder();
                    String[] imgSegs = imageSelector.split("\\|\\|", -1);
                    for (int i = 0; i < imgSegs.length; i++) {
                        if (i % 2 == 0) {
                            String[] parts = parseSelectorAttr(imgSegs[i].trim());
                            Elements els = item.select(parts[0]);
                            String val;
                            if ("html".equalsIgnoreCase(parts[1])) {
                                val = els.html();
                            } else if (parts[1] != null && !parts[1].isEmpty()) {
                                val = els.attr("abs:" + parts[1]);
                                if (val.isEmpty()) val = els.attr(parts[1]);
                            } else {
                                val = els.attr("abs:src");
                                if (val.isEmpty()) val = els.attr("src");
                                if (val.isEmpty()) val = els.attr("data-src");
                                if (val.isEmpty()) val = els.attr("data-original");
                                if (val.isEmpty()) val = els.attr("data-lazy-src");
                                if (val.isEmpty()) val = els.attr("data-original-src");
                                if (val.isEmpty()) val = els.attr("data-actualsrc");
                            }
                            if (val.isEmpty()) { image = ""; break; }
                            imgSb.append(val);
                        } else {
                            imgSb.append(imgSegs[i]);
                        }
                    }
                    image = imgSb.length() > 0 ? imgSb.toString() : "";
                } else {
                    String[] imgParts = parseSelectorAttr(imageSelector);
                    Elements imgEls = item.select(imgParts[0]);
                    if (!imgParts[1].isEmpty()) {
                        if ("html".equalsIgnoreCase(imgParts[1])) {
                            image = imgEls.html();
                        } else {
                            image = imgEls.attr("abs:" + imgParts[1]);
                            if (image.isEmpty()) image = imgEls.attr(imgParts[1]);
                        }
                    } else {
                        image = imgEls.attr("abs:src");
                        if (image.isEmpty()) image = imgEls.attr("src");
                        if (image.isEmpty()) image = imgEls.attr("data-src");
                        if (image.isEmpty()) image = imgEls.attr("data-original");
                        if (image.isEmpty()) image = imgEls.attr("data-lazy-src");
                        if (image.isEmpty()) image = imgEls.attr("data-original-src");
                        if (image.isEmpty()) image = imgEls.attr("data-actualsrc");
                    }
                }
                image = resolveUrl(baseUri, image);
            }

            // --- 时间 ---
            String time = (timeSelector != null && !timeSelector.isEmpty())
                    ? extractCssMulti(item, timeSelector, null) : "";

            // --- 摘要 ---
            String summary = (summarySelector != null && !summarySelector.isEmpty())
                    ? extractCssMulti(item, summarySelector, null) : "";

            if (!title.isEmpty()) {
                NewsItem newsItem = new NewsItem(title, image, time, summary);
                newsItem.setDetailUrl(link);
                result.add(newsItem);
            }
        }
        return result;
    }

    // ================== XPath 解析 ==================

    /**
     * XPath 解析
     * 流程：Jsoup Document -> W3CDom 转换 -> XPath.evaluate() 选取列表项 ->
     *       对每一项 XPath.evaluate() 提取标题、链接、图片、时间、摘要
     * 注意：XPath 模式下需要用 .// 表示相对当前节点的路径
     *
     * 属性提取（linkSelector / imageSelector）支持两种写法：
     *   .//a/@href     → 直接取 href 属性（推荐）
     *   .//a           → 取元素本身的文本（与 titleSelector 相同逻辑）
     */
    static List<NewsItem> parseByXpath(Document jsoupDoc, String baseUri,
                                                String itemXpath,
                                                String titleXpath, String linkXpath,
                                                String imageXpath, String timeXpath,
                                                String summaryXpath) throws Exception {
        List<NewsItem> result = new ArrayList<>();
        org.w3c.dom.Document w3cDoc = new org.jsoup.helper.W3CDom().fromJsoup(jsoupDoc);
        XPath xpath = XPathFactory.newInstance().newXPath();

        NodeList items = (NodeList) xpath.evaluate(itemXpath, w3cDoc, XPathConstants.NODESET);

        for (int i = 0; i < items.getLength(); i++) {
            org.w3c.dom.Node itemNode = items.item(i);

            String title = safeXpath(xpath, titleXpath, itemNode);
            String link = resolveUrl(baseUri, safeXpathFlexible(xpath, linkXpath, itemNode));
            String image = "";
            if (imageXpath != null && !imageXpath.isEmpty()) {
                image = resolveUrl(baseUri, safeXpathFlexible(xpath, imageXpath, itemNode));
            }
            String time = (timeXpath != null && !timeXpath.isEmpty())
                    ? safeXpath(xpath, timeXpath, itemNode) : "";
            String summary = (summaryXpath != null && !summaryXpath.isEmpty())
                    ? safeXpath(xpath, summaryXpath, itemNode) : "";

            if (!title.isEmpty()) {
                NewsItem newsItem = new NewsItem(title, image, time, summary);
                newsItem.setDetailUrl(link);
                result.add(newsItem);
            }
        }
        return result;
    }

    /** 安全的 XPath 文本提取：如果解析出错返回空字符串，避免崩溃 */
    static String safeXpath(XPath xpath, String expr, org.w3c.dom.Node node) {
        try {
            return xpath.evaluate(expr, node);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 灵活的 XPath 取值：支持 @attr 属性提取和普通文本提取
     * 如果表达式以 @xxx 结尾，自动作为属性提取；否则取文本
     * 与旧 safeXpathAttr 不同，不硬编码属性名
     */
    static String safeXpathFlexible(XPath xpath, String expr, org.w3c.dom.Node node) {
        try {
            org.w3c.dom.Node result = (org.w3c.dom.Node) xpath.evaluate(expr, node, XPathConstants.NODE);
            if (result == null) return "";
            // Attr 节点：直接返回值（适用于 @href、@src、@data-src 等）
            if (result.getNodeType() == org.w3c.dom.Node.ATTRIBUTE_NODE) {
                return result.getNodeValue();
            }
            // Element 节点：取文本
            return result.getTextContent();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 将相对 URL 解析为绝对 URL（基于文档 baseUri）
     * 例如：baseUri=https://example.com/news/，url=/article/123 -> https://example.com/article/123
     * 如果 url 已经是绝对路径（以协议开头），直接返回
     */
    static String resolveUrl(String baseUri, String url) {
        if (url == null || url.isEmpty() || baseUri == null || baseUri.isEmpty()) {
            return url;
        }
        // 如果已经是绝对 URL（以协议开头），直接返回
        if (url.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")) {
            return url;
        }
        try {
            return new URL(new URL(baseUri), url).toString();
        } catch (Exception e) {
            return url;
        }
    }

    // ================== CSS + JSON 混合解析 ==================

    /**
     * CSS+JSON 混合解析：先用 CSS 选择器选中 HTML 元素，取其 text() 内容作为 JSON 解析
     * 适用于：页面上某些标签内含 JSON 数据（如 script#data、span#state 等）
     * 流程：解析 HTML -> CSS 选中元素 -> text() 取 JSON 字符串 -> 解析 JSON -> 提取字段
     */
    static List<NewsItem> parseByCssThenJson(String rawBody, String baseUri,
                                                      String itemSelector, String titlePath,
                                                      String linkPath, String imagePath,
                                                      String timePath, String summaryPath,
                                                      String arrayPath) {
        Document doc = Jsoup.parse(rawBody);
        Elements items = doc.select(itemSelector);
        List<NewsItem> result = new ArrayList<>();

        for (Element item : items) {
            // script/style 标签的内容存为 DataNode，用 data() 获取；普通标签用 text()
            String jsonText = item.data().trim();
            if (jsonText.isEmpty()) {
                jsonText = item.text().trim();
            }
            if (jsonText.isEmpty()) continue;

            try {
                JsonElement root = JsonParser.parseString(jsonText);
                if (root == null || root.isJsonNull()) continue;

                // 获取要迭代的数组：
                // 1. 如果提供了 arrayPath，从 JSON 中导航到该路径得到数组
                // 2. 如果未提供 arrayPath 且顶层是数组，直接用
                // 3. 如果未提供 arrayPath 且顶层是对象，视为单个数据项
                JsonArray dataArray;

                if (arrayPath != null && !arrayPath.isEmpty()) {
                    // 有数组路径：用 navigateToJsonArray 导航到路径获取数组
                    dataArray = navigateToJsonArray(root, arrayPath);
                    if (dataArray == null || dataArray.size() == 0) {
                        continue; // 路径下找不到数组，跳过
                    }
                } else if (root.isJsonArray()) {
                    dataArray = root.getAsJsonArray();
                } else if (root.isJsonObject()) {
                    // 无数组路径且顶层是对象：直接当单条处理
                    dataArray = new JsonArray();
                    dataArray.add(root);
                } else {
                    continue;
                }

                for (JsonElement element : dataArray) {
                    if (element == null || !element.isJsonObject()) continue;
                    JsonObject obj = element.getAsJsonObject();

                    String title = navigateToJsonString(obj, titlePath);
                    String link = resolveUrl(baseUri, navigateToJsonString(obj, linkPath));
                    String image = (imagePath != null && !imagePath.isEmpty())
                            ? resolveUrl(baseUri, navigateToJsonString(obj, imagePath)) : "";
                    String time = (timePath != null && !timePath.isEmpty())
                            ? navigateToJsonString(obj, timePath) : "";
                    String summary = (summaryPath != null && !summaryPath.isEmpty())
                            ? navigateToJsonString(obj, summaryPath) : "";

                    if (!title.isEmpty()) {
                        NewsItem newsItem = new NewsItem(title, image, time, summary);
                        newsItem.setDetailUrl(link);
                        result.add(newsItem);
                    }
                }
            } catch (Exception e) {
                AppLogger.w(TAG, "parseByCssThenJson: 元素 text 不是合法 JSON，跳过", e);
            }
        }

        return result;
    }

    // ================== JSON 解析 ==================

    /**
     * JSON 解析入口
     * 流程：parse JSON 字符串 -> 按点号路径导航到数组 -> 遍历每个元素提取字段
     * 支持多层嵌套路径，如 itemSelector="data.list" titleSelector="title_info.text"
     */
    static List<NewsItem> parseByJson(String jsonBody, String baseUri,
                                               String itemPath, String titlePath,
                                               String linkPath, String imagePath,
                                               String timePath, String summaryPath) {
        List<NewsItem> result = new ArrayList<>();
        JsonElement root = JsonParser.parseString(jsonBody);

        // 按点号路径导航到目标数组
        JsonArray items = navigateToJsonArray(root, itemPath);

        for (JsonElement element : items) {
            if (element == null || !element.isJsonObject()) continue;
            JsonObject obj = element.getAsJsonObject();

            String title = navigateToJsonString(obj, titlePath);
            String link = resolveUrl(baseUri, navigateToJsonString(obj, linkPath));
            String image = (imagePath != null && !imagePath.isEmpty())
                    ? resolveUrl(baseUri, navigateToJsonString(obj, imagePath)) : "";
            String time = (timePath != null && !timePath.isEmpty())
                    ? navigateToJsonString(obj, timePath) : "";
            String summary = (summaryPath != null && !summaryPath.isEmpty())
                    ? navigateToJsonString(obj, summaryPath) : "";

            if (!title.isEmpty()) {
                NewsItem newsItem = new NewsItem(title, image, time, summary);
                newsItem.setDetailUrl(link);
                result.add(newsItem);
            }
        }
        return result;
    }

    /**
     * 按点号路径导航 JSON 树，返回目标数组
     * 例如 root = { "data": { "list": [...] } }, path = "data.list" -> 返回数组
     * 支持路径中任意位置出现数组，会自动展开合并：
     *   data.modules.radios -> 若 modules 是数组，则取每个 module 的 radios 合并
     * 支持下标索引语法 [N] 来取数组中特定位置的元素：
     *   data.modules[0].radios -> 取 modules 数组的第 1 个元素中的 radios
     *   data.list[1].items    -> 取 list 数组的第 2 个元素中的 items
     * 支持任意层深度：path = "a.b.c" -> root["a"]["b"]["c"]
     */
    static JsonArray navigateToJsonArray(JsonElement root, String path) {
        if (root == null || path == null || path.trim().isEmpty()) return new JsonArray();
        // $ 表示根元素本身，直接返回
        if ("$".equals(path.trim())) {
            if (root.isJsonArray()) {
                return root.getAsJsonArray();
            }
            JsonArray single = new JsonArray();
            single.add(root);
            return single;
        }
        String[] parts = path.trim().split("\\.");

        // currents 维护当前层的所有元素，处理数组展开
        List<JsonElement> currents = new ArrayList<>();
        currents.add(root);

        for (String part : parts) {
            // 解析下标索引 [N]
            int bracketStart = part.indexOf('[');
            int bracketEnd = part.indexOf(']');
            boolean hasIndex = bracketStart > 0 && bracketEnd > bracketStart;
            String fieldName = hasIndex ? part.substring(0, bracketStart) : part;
            int index = -1;
            if (hasIndex) {
                try {
                    index = Integer.parseInt(part.substring(bracketStart + 1, bracketEnd));
                } catch (NumberFormatException e) {
                    AppLogger.w(TAG, "navigateToJsonArray: 下标解析失败: " + part, e);
                }
            }

            List<JsonElement> next = new ArrayList<>();
            for (JsonElement elem : currents) {
                if (elem == null || elem.isJsonNull()) continue;
                if (elem.isJsonObject()) {
                    JsonElement child = elem.getAsJsonObject().get(fieldName);
                    if (child != null && !child.isJsonNull()) {
                        if (hasIndex && child.isJsonArray()) {
                            // 带下标：取数组中指定位置的元素
                            JsonArray arr = child.getAsJsonArray();
                            if (index >= 0 && index < arr.size()) {
                                next.add(arr.get(index));
                            }
                        } else {
                            next.add(child);
                        }
                    }
                } else if (elem.isJsonArray()) {
                    // 当前层是数组：从每个元素中取 fieldName
                    for (JsonElement arrElem : elem.getAsJsonArray()) {
                        if (arrElem.isJsonObject()) {
                            JsonElement child = arrElem.getAsJsonObject().get(fieldName);
                            if (child != null && !child.isJsonNull()) {
                                if (hasIndex && child.isJsonArray()) {
                                    JsonArray arr = child.getAsJsonArray();
                                    if (index >= 0 && index < arr.size()) {
                                        next.add(arr.get(index));
                                    }
                                } else {
                                    next.add(child);
                                }
                            }
                        }
                    }
                }
            }
            currents = next;
        }

        // 收集所有元素合并为结果数组
        JsonArray result = new JsonArray();
        for (JsonElement elem : currents) {
            if (elem.isJsonArray()) {
                for (JsonElement item : elem.getAsJsonArray()) {
                    result.add(item);
                }
            } else if (elem != null && !elem.isJsonNull()) {
                // 非数组元素（如通过 [N] 取到的单个对象）也加入结果
                result.add(elem);
            }
        }
        return result;
    }

    /**
     * 按点号路径从 JSON 对象中提取字符串值
     * 例如 obj = { "title_info": { "text": "Hello" } }, path = "title_info.text" -> "Hello"
     * 支持下标索引语法 [N]：
     *   obj = { "author": [{"name": "Tom"}, {"name": "Jerry"}] }, path = "author[0].name" -> "Tom"
     * 支持数组展开：如果最终结果是纯量数组，自动用逗号连接
     *   obj = { "tags": ["news", "tech"] }, path = "tags" -> "news,tech"
     * 支持多字段拼接语法 ||：
     *   path = "start||end"         -> "20:00 21:00"（空格分隔）
     *   path = "start||-||end"     -> "20:00-21:00"（自定义分隔符）
     *   path = "start|| ~ ||end"   -> "20:00 ~ 21:00"
     * 支持路径中任意节点不存在的情况，此时返回空字符串
     */
    static String navigateToJsonString(JsonObject obj, String path) {
        if (obj == null || path == null || path.trim().isEmpty()) return "";

        // 多字段拼接：用 || 分割
        if (path.contains("||")) {
            String[] segments = path.split("\\|\\|", -1);
            StringBuilder sb = new StringBuilder();
            // 偶数个段：全部是字段路径，用空格拼接
            // 奇数个段（≥3）：偶数位是路径，奇数位是字面分隔符
            // 例如 start||end         → [start, end]         → "20:00 21:00"
            // 例如 start||-||end     → [start, -, end]      → "20:00-21:00"
            if (segments.length % 2 == 0) {
                boolean prevResolved = false;
                for (int i = 0; i < segments.length; i++) {
                    String segment = segments[i].trim();
                    String raw = navigateToJsonStringSingle(obj, segment);
                    boolean resolved = !raw.isEmpty();
                    String val = resolved ? raw : segment;
                    // 两个都是取到的字段值才加空格；包含字面文本就直拼
                    if (i > 0 && prevResolved && resolved) {
                        sb.append(" ");
                    }
                    sb.append(val);
                    prevResolved = resolved;
                }
            } else {
                for (int i = 0; i < segments.length; i++) {
                    if (i % 2 == 0) {
                        String val = navigateToJsonStringSingle(obj, segments[i].trim());
                        if (val.isEmpty()) return "";
                        sb.append(val);
                    } else {
                        sb.append(segments[i]);
                    }
                }
            }
            return sb.toString();
        }

        return navigateToJsonStringSingle(obj, path);
    }

    /**
     * 从 JsonElement（对象或数组）中按路径取值
     * 如果根是数组，路径直接用 [0].field 语法
     */
    static String navigateToJsonString(JsonElement root, String path) {
        if (root == null || path == null || path.trim().isEmpty()) return "";
        
        if (root.isJsonObject()) {
            return navigateToJsonString(root.getAsJsonObject(), path);
        } else if (root.isJsonArray()) {
            // 数组根，路径形如 [0].field
            JsonArray arr = root.getAsJsonArray();
            path = path.trim();
            if (path.startsWith("[")) {
                int close = path.indexOf(']');
                if (close > 0) {
                    try {
                        int idx = Integer.parseInt(path.substring(1, close));
                        if (idx >= 0 && idx < arr.size()) {
                            JsonElement item = arr.get(idx);
                            String rest = path.substring(close + 1);
                            if (rest.startsWith(".")) rest = rest.substring(1);
                            if (rest.isEmpty()) {
                                return item.isJsonPrimitive() ? item.getAsString() : item.toString();
                            }
                            if (item.isJsonObject()) {
                                return navigateToJsonString(item.getAsJsonObject(), rest);
                            } else if (item.isJsonArray()) {
                                // 嵌套数组直接用 [n] 继续
                                return navigateToJsonString(item, rest);
                            }
                        }
                    } catch (NumberFormatException e) {
                        AppLogger.w(TAG, "navigateToJsonString: 下标解析失败", e);
                    }
                }
            }
            return "";
        }
        return root.isJsonPrimitive() ? root.getAsString() : "";
    }

    /** 提取单个路径的值 */
    static String navigateToJsonStringSingle(JsonObject obj, String path) {
        if (obj == null || path == null || path.trim().isEmpty()) return "";
        String[] parts = path.trim().split("\\.");
        JsonElement current = obj;
        for (String part : parts) {
            if (current == null || current.isJsonNull()) return "";

            // 解析下标索引 [N]
            int bracketStart = part.indexOf('[');
            int bracketEnd = part.indexOf(']');
            boolean hasIndex = bracketStart > 0 && bracketEnd > bracketStart;
            String fieldName = hasIndex ? part.substring(0, bracketStart) : part;

            // 按字段名导航
            if (current.isJsonObject()) {
                current = current.getAsJsonObject().get(fieldName);
            } else if (current.isJsonArray()) {
                // 当前是数组：如果带下标 [N] 取特定元素，否则尝试展开提取 fieldName
                if (hasIndex && fieldName.isEmpty()) {
                    // 纯下标如 [0]
                    try {
                        int idx = Integer.parseInt(part.substring(bracketStart + 1, bracketEnd));
                        JsonArray arr = current.getAsJsonArray();
                        current = (idx >= 0 && idx < arr.size()) ? arr.get(idx) : null;
                    } catch (NumberFormatException e) {
                        return "";
                    }
                } else {
                    // 尝试从每个数组元素取 fieldName，返回第一个非空值
                    for (JsonElement arrElem : current.getAsJsonArray()) {
                        if (arrElem.isJsonObject()) {
                            JsonElement child = arrElem.getAsJsonObject().get(fieldName);
                            if (child != null && !child.isJsonNull()) {
                                current = child;
                                break;
                            }
                        }
                    }
                }
            } else {
                return "";
            }

            // 如果带下标 [N] 且结果为数组，取特定位置的元素
            if (hasIndex && current != null && current.isJsonArray()) {
                try {
                    int index = Integer.parseInt(part.substring(bracketStart + 1, bracketEnd));
                    JsonArray arr = current.getAsJsonArray();
                    if (index >= 0 && index < arr.size()) {
                        current = arr.get(index);
                    } else {
                        return "";
                    }
                } catch (NumberFormatException e) {
                    return "";
                }
            }
        }
        if (current != null && !current.isJsonNull()) {
            if (current.isJsonPrimitive()) {
                return current.getAsString();
            }
            if (current.isJsonArray()) {
                // 纯量数组展开：用逗号连接
                JsonArray arr = current.getAsJsonArray();
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < arr.size(); i++) {
                    JsonElement el = arr.get(i);
                    if (el != null && el.isJsonPrimitive()) {
                        if (sb.length() > 0) sb.append(",");
                        sb.append(el.getAsString());
                    }
                }
                if (sb.length() > 0) return sb.toString();
            }
            return current.toString();
        }
        return "";
    }

    // ================== 详情页单字段提取（视频URL等） ==================

    /**
     * 从详情页中提取单个字段值（如视频URL）
     * 在新线程中执行，通过 Callback 返回结果
     * @param url          详情页 URL
     * @param selectorType "css" / "xpath" / "json"
     * @param selector     提取该字段的 CSS/XPath 选择器 或 JSON 路径
     * @param headersJson  自定义请求头（JSON 格式字符串），可以为 null
     * @param extractEnabled 是否启用字符串截取
     * @param extractStart 截取开始标记
     * @param extractEnd   截取结束标记
     * @param callback     回调
     */
    public static void extractField(String url, String selectorType,
                                     String selector,
                                     String headersJson,
                                     boolean extractEnabled,
                                     String extractStart,
                                     String extractEnd,
                                     OnFieldExtracted callback) {
        executor.submit(() -> {
            try {
                String value = "";

                if ("json".equalsIgnoreCase(selectorType)) {
                    // JSON 路径模式（支持对象和数组根）
                    String rawBody = fetchRawText(url, headersJson);
                    String jsonBody;
                    if (extractEnabled && extractStart != null && !extractStart.isEmpty()) {
                        jsonBody = extractBetween(rawBody, extractStart, extractEnd);
                        if (jsonBody == null) jsonBody = rawBody;
                    } else {
                        jsonBody = rawBody;
                    }
                    try {
                        JsonElement root = JsonParser.parseString(jsonBody);
                        if (root != null) {
                            value = navigateToJsonString(root, selector);
                        }
                    } catch (Exception e) {
                        // JSON 解析失败（如截取结果不是合法 JSON），value 保持空字符串
                        AppLogger.w(TAG, "extractField: JSON 解析失败", e);
                    }
                    

                } else {
                    Document doc = fetchDocument(url, headersJson);

                    if ("xpath".equalsIgnoreCase(selectorType)) {
                        org.w3c.dom.Document w3cDoc = new org.jsoup.helper.W3CDom().fromJsoup(doc);
                        XPath xpath = XPathFactory.newInstance().newXPath();
                        try {
                            org.w3c.dom.Node node = (org.w3c.dom.Node) xpath.evaluate(selector, w3cDoc, XPathConstants.NODE);
                            if (node != null) {
                                if (node.getNodeType() == org.w3c.dom.Node.ATTRIBUTE_NODE) {
                                    value = node.getNodeValue();
                                } else {
                                    value = node.getTextContent();
                                }
                            }
                        } catch (Exception e) {
                            AppLogger.w(TAG, "XPath evaluate 失败", e);
                        }
                    } else {
                        // CSS 模式
                        String[] parts = parseSelectorAttr(selector);
                        Elements matched = doc.select(parts[0]);
                        if (!matched.isEmpty()) {
                            if ("html".equalsIgnoreCase(parts[1])) {
                                value = matched.html();
                            } else if (parts[1] != null && !parts[1].isEmpty()) {
                                value = matched.attr("abs:" + parts[1]);
                                if (value.isEmpty()) value = matched.attr(parts[1]);
                            } else {
                                value = matched.attr("abs:src");
                                if (value.isEmpty()) value = matched.attr("src");
                                if (value.isEmpty()) value = matched.attr("href");
                                if (value.isEmpty()) value = matched.attr("data-src");
                                if (value.isEmpty()) value = matched.attr("data-url");
                                if (value.isEmpty()) value = matched.attr("data-video");
                                if (value.isEmpty()) value = matched.text();
                            }
                        }
                    }

                    // 解析相对 URL
                    value = resolveUrl(doc.baseUri(), value);
                }

                final String result = value;
                callback.onResult(result);
            } catch (Exception e) {
                AppLogger.e(TAG, "extractField() 提取失败", e);
                callback.onError(e.getClass().getSimpleName() + ": " +
                        (e.getMessage() != null ? e.getMessage() : "(无错误信息)"));
            }
        });
    }

    /** 兼容旧调用（不带截取参数的 extractField） */
    public static void extractField(String url, String selectorType,
                                     String selector,
                                     String headersJson,
                                     OnFieldExtracted callback) {
        extractField(url, selectorType, selector, headersJson,
                false, null, null, callback);
    }

    /** 单字段提取回调 */
    public interface OnFieldExtracted {
        void onResult(String value);
        void onError(String errorMessage);
    }

    // ================== 详情页正文提取 ==================

    /**
     * 使用配置的选择器提取详情页内容（在新线程中执行）
     * 支持字符串截取模式：先从原始 HTML 中截取标记间内容，再用选择器解析
     */
    /**
     * 应用详情页过滤选择器：从 HTML 中移除匹配的元素
     * @param bodyHtml 正文 HTML
     * @param filterSelectors 逗号分隔的 CSS 选择器列表（如 ".tips,.notice,.statement"）
     * @return 过滤后的 HTML
     */
    static String applyDetailFilters(String bodyHtml, String filterSelectors) {
        if (bodyHtml == null || bodyHtml.isEmpty() ||
                filterSelectors == null || filterSelectors.trim().isEmpty()) {
            return bodyHtml;
        }
        try {
            org.jsoup.nodes.Document doc = Jsoup.parse(bodyHtml);
            String[] selectors = filterSelectors.split(",");
            for (String sel : selectors) {
                String trimmed = sel.trim();
                if (!trimmed.isEmpty()) {
                    doc.select(trimmed).remove();
                }
            }
            return doc.body().html();
        } catch (Exception e) {
            AppLogger.w(TAG, "applyDetailFilters: 过滤失败", e);
            return bodyHtml;
        }
    }

    public static void extractDetail(String url, String selectorType,
                                      String contentSel, String titleSel,
                                      String timeSel, String imageSel,
                                      boolean detailExtractEnabled,
                                      String detailExtractStart,
                                      String detailExtractEnd,
                                      String filterSelectors,
                                      CallbackDetail callback) {
        executor.submit(() -> {
            try {
                // B站视频详情页：专用提取器（从 __INITIAL_STATE__ 解析）
                if (!detailExtractEnabled && url != null && url.contains("bilibili.com/video/")) {
                    tryExtractBilibiliDetail(url, callback);
                    return;
                }

                // 步骤1：获取原始内容（支持字符串截取）
                String rawBody;
                if (detailExtractEnabled && detailExtractStart != null && !detailExtractStart.isEmpty()) {
                    rawBody = fetchRawText(url, null);
                    String extracted = extractBetween(rawBody, detailExtractStart, detailExtractEnd);
                    if (extracted == null) {
                        callback.onError("截取失败：未找到指定标记");
                        return;
                    }
                    rawBody = extracted;
                } else {
                    rawBody = null;
                }

                // 步骤2：根据选择器类型解析内容
                Document doc = null;
                JsonElement jsonRoot = null;

                if ("json".equalsIgnoreCase(selectorType)) {
                    // JSON 路径模式：直接获取原始文本，解析为 JSON
                    String jsonBody;
                    if (rawBody != null) {
                        jsonBody = rawBody;
                    } else {
                        jsonBody = fetchRawText(url, null);
                    }
                    jsonRoot = JsonParser.parseString(jsonBody);
                } else {
                    // CSS / XPath 模式：解析为 HTML Document
                    if (rawBody != null) {
                        doc = Jsoup.parse("<html><body><div id='extracted'>" +
                                rawBody.replace("&", "&amp;")
                                        .replace("<", "&lt;")
                                        .replace(">", "&gt;")
                                + "</div></body></html>");
                    } else {
                        doc = fetchDocument(url, null);
                    }
                }

                // --- 提取正文 HTML ---
                String bodyHtml;
                String contentSelTrim = (contentSel != null) ? contentSel.trim() : "";

                if ("json".equalsIgnoreCase(selectorType) && jsonRoot != null && !contentSelTrim.isEmpty()) {
                    // JSON 路径提取正文（支持对象和数组根）
                    String extractedContent = navigateToJsonString(jsonRoot, contentSel);
                    bodyHtml = (extractedContent != null) ? extractedContent : "";
                } else if ("xpath".equalsIgnoreCase(selectorType) && !contentSelTrim.isEmpty()) {
                    org.w3c.dom.Document w3cDoc = new org.jsoup.helper.W3CDom().fromJsoup(doc);
                    XPath xpath = XPathFactory.newInstance().newXPath();
                    org.w3c.dom.Node contentNode = (org.w3c.dom.Node) xpath.evaluate(contentSel, w3cDoc, XPathConstants.NODE);
                    if (contentNode != null) {
                        javax.xml.transform.Transformer transformer =
                                javax.xml.transform.TransformerFactory.newInstance().newTransformer();
                        transformer.setOutputProperty(javax.xml.transform.OutputKeys.OMIT_XML_DECLARATION, "yes");
                        java.io.StringWriter writer = new java.io.StringWriter();
                        transformer.transform(new javax.xml.transform.dom.DOMSource(contentNode),
                                new javax.xml.transform.stream.StreamResult(writer));
                        org.jsoup.nodes.Document contentDoc = Jsoup.parse(writer.toString());
                        bodyHtml = contentDoc.body().html();
                    } else {
                        bodyHtml = doc.body().html();
                    }
                } else {
                    // CSS 模式（默认）
                    Element contentEl = doc.selectFirst(contentSel);
                    if (contentEl != null) {
                        Elements imgs = contentEl.select("img");
                        for (Element img : imgs) {
                            String src = img.attr("abs:src");
                            if (src.isEmpty()) src = img.attr("src");
                            if (!src.isEmpty()) img.attr("src", src);
                        }
                        bodyHtml = contentEl.html();
                    } else {
                        bodyHtml = doc.body().html();
                    }
                }
                bodyHtml = ArticleCleaner.cleanImageAttributes(bodyHtml);

                // 应用详情页过滤选择器：移除匹配的元素（如"免责声明"、"相关说明"等）
                bodyHtml = applyDetailFilters(bodyHtml, filterSelectors);

                // --- 提取标题 ---
                String title = "";
                if (titleSel != null && !titleSel.isEmpty()) {
                    if ("json".equalsIgnoreCase(selectorType) && jsonRoot != null) {
                        title = navigateToJsonString(jsonRoot, titleSel);
                    } else if ("xpath".equalsIgnoreCase(selectorType)) {
                        org.w3c.dom.Document w3cDoc = new org.jsoup.helper.W3CDom().fromJsoup(doc);
                        XPath xpath = XPathFactory.newInstance().newXPath();
                        try {
                            title = xpath.evaluate(titleSel, w3cDoc);
                        } catch (Exception e) {
                            AppLogger.w(TAG, "XPath evaluate 失败", e);
                        }
                    } else {
                        Element titleEl = doc.selectFirst(titleSel);
                        if (titleEl != null) title = titleEl.text();
                    }
                }
                if (title.isEmpty() && doc != null) {
                    title = doc.select("meta[property=og:title]").attr("content");
                }
                if (title.isEmpty() && doc != null) {
                    title = doc.title();
                }

                String cleanHtml = ArticleCleaner.buildArticleHtml(title, bodyHtml, url);
                callback.onSuccess(cleanHtml);
            } catch (Exception e) {
                AppLogger.e(TAG, "extractDetail() 提取详情页失败: " + url, e);
                callback.onError(e.getMessage());
            }
        });
    }

    /** 兼容旧调用（不带截取参数和过滤参数的 extractDetail） */
    public static void extractDetail(String url, String selectorType,
                                      String contentSel, String titleSel,
                                      String timeSel, String imageSel,
                                      CallbackDetail callback) {
        extractDetail(url, selectorType, contentSel, titleSel, timeSel, imageSel,
                false, null, null, null, callback);
    }

    // ================== Bilibili 视频详情页提取 ==================

    /**
     * 从 Bilibili 视频详情页的 window.__INITIAL_STATE__ 中提取数据
     * B站页面虽然动态加载，但首屏 HTML 中嵌了完整视频数据的 JSON
     */
    private static void tryExtractBilibiliDetail(String url, CallbackDetail callback) {
        try {
            String rawBody = fetchRawText(url, null);

            // 找到 window.__INITIAL_STATE__ 的位置
            String marker = "window.__INITIAL_STATE__=";
            int startIdx = rawBody.indexOf(marker);
            if (startIdx == -1) {
                callback.onError("未找到 Bilibili 视频数据（__INITIAL_STATE__）");
                return;
            }

            // 定位到 JSON 开始（第一个 {）
            int jsonStart = rawBody.indexOf('{', startIdx + marker.length());
            if (jsonStart == -1) {
                callback.onError("Bilibili 视频数据格式异常");
                return;
            }

            // 花括号匹配，提取完整 JSON 对象
            int braceCount = 0;
            int jsonEnd = -1;
            for (int i = jsonStart; i < rawBody.length(); i++) {
                char c = rawBody.charAt(i);
                if (c == '{') braceCount++;
                else if (c == '}') {
                    braceCount--;
                    if (braceCount == 0) {
                        jsonEnd = i + 1;
                        break;
                    }
                }
            }
            if (jsonEnd == -1) {
                callback.onError("Bilibili 视频数据格式异常（括号不匹配）");
                return;
            }

            String jsonStr = rawBody.substring(jsonStart, jsonEnd);
            JsonObject root = JsonParser.parseString(jsonStr).getAsJsonObject();

            // 提取视频数据
            JsonObject videoData = root.getAsJsonObject("videoData");
            if (videoData == null) {
                callback.onError("未找到 Bilibili 视频数据（videoData）");
                return;
            }

            String title = optString(videoData, "title");
            String desc = optString(videoData, "desc");
            String pic = optString(videoData, "pic");
            long pubdate = videoData.has("pubdate") ? videoData.get("pubdate").getAsLong() : 0;
            long duration = videoData.has("duration") ? videoData.get("duration").getAsLong() : 0;

            // 作者信息
            String authorName = "";
            String authorFace = "";
            if (videoData.has("owner")) {
                JsonObject owner = videoData.getAsJsonObject("owner");
                authorName = optString(owner, "name");
                authorFace = optString(owner, "face");
            }

            // 统计数据
            String statView = "", statLike = "", statCoin = "", statFav = "", statShare = "";
            if (videoData.has("stat")) {
                JsonObject stat = videoData.getAsJsonObject("stat");
                statView = formatNumber(optLong(stat, "view"));
                statLike = formatNumber(optLong(stat, "like"));
                statCoin = formatNumber(optLong(stat, "coin"));
                statFav = formatNumber(optLong(stat, "favorite"));
                statShare = formatNumber(optLong(stat, "share"));
            }

            // 发布时间格式化
            String pubDateStr = "";
            if (pubdate > 0) {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA);
                pubDateStr = sdf.format(new java.util.Date(pubdate * 1000));
            }

            // 时长格式化
            String durationStr = "";
            if (duration > 0) {
                long min = duration / 60;
                long sec = duration % 60;
                durationStr = min + ":" + (sec < 10 ? "0" : "") + sec;
            }

            // 构建展示用的 JSON 作为正文（视频页面没有传统"正文"）
            // 用表格形式展示视频信息
            StringBuilder bodyHtml = new StringBuilder();
            bodyHtml.append("<div class='bili-video'>");

            // 封面图
            if (pic != null && !pic.isEmpty()) {
                bodyHtml.append("<div style='text-align:center;margin-bottom:16px;'>")
                        .append("<img src='").append(pic).append("' style='max-width:100%;border-radius:8px;'")
                        .append(" referrerpolicy='no-referrer' onerror='this.style.display=\"none\"'>")
                        .append("</div>");
            }

            // 视频信息表格
            bodyHtml.append("<table style='width:100%;border-collapse:collapse;margin-bottom:16px;'>");

            if (!durationStr.isEmpty()) {
                bodyHtml.append("<tr><td style='padding:6px 12px;font-weight:bold;color:#666;width:80px;'>时长</td>")
                        .append("<td style='padding:6px 12px;'>").append(durationStr).append("</td></tr>");
            }
            if (!authorName.isEmpty()) {
                bodyHtml.append("<tr><td style='padding:6px 12px;font-weight:bold;color:#666;'>UP主</td>")
                        .append("<td style='padding:6px 12px;'>").append(escapeHtml(authorName)).append("</td></tr>");
            }
            if (!pubDateStr.isEmpty()) {
                bodyHtml.append("<tr><td style='padding:6px 12px;font-weight:bold;color:#666;'>发布时间</td>")
                        .append("<td style='padding:6px 12px;'>").append(pubDateStr).append("</td></tr>");
            }
            bodyHtml.append("</table>");

            // 统计数据
            if (!statView.isEmpty()) {
                bodyHtml.append("<div style='display:flex;flex-wrap:wrap;gap:12px;margin-bottom:16px;padding:12px;background:#f5f5f5;border-radius:8px;'>");
                bodyHtml.append("<span>播放 ").append(statView).append("</span>");
                if (!statLike.isEmpty()) bodyHtml.append("<span>点赞 ").append(statLike).append("</span>");
                if (!statCoin.isEmpty()) bodyHtml.append("<span>硬币 ").append(statCoin).append("</span>");
                if (!statFav.isEmpty()) bodyHtml.append("<span>收藏 ").append(statFav).append("</span>");
                if (!statShare.isEmpty()) bodyHtml.append("<span>分享 ").append(statShare).append("</span>");
                bodyHtml.append("</div>");
            }

            // 视频简介
            if (desc != null && !desc.isEmpty()) {
                bodyHtml.append("<h3 style='margin:16px 0 8px;font-size:16px;'>简介</h3>")
                        .append("<div style='line-height:1.8;color:#333;white-space:pre-wrap;'>")
                        .append(escapeHtml(desc)).append("</div>");
            }

            bodyHtml.append("</div>");

            String cleanHtml = ArticleCleaner.buildArticleHtml(title, bodyHtml.toString(), url);
            callback.onSuccess(cleanHtml);
        } catch (Exception e) {
            callback.onError("B站详情提取失败: " + e.getMessage());
        }
    }

    /** 从 JsonObject 安全获取字符串 */
    private static String optString(JsonObject obj, String key) {
        if (obj != null && obj.has(key) && !obj.get(key).isJsonNull()) {
            return obj.get(key).getAsString();
        }
        return "";
    }

    /** 从 JsonObject 安全获取 long */
    private static long optLong(JsonObject obj, String key) {
        if (obj != null && obj.has(key) && !obj.get(key).isJsonNull()) {
            return obj.get(key).getAsLong();
        }
        return 0;
    }

    /** 大数字格式化（12345 -> "12,345"） */
    private static String formatNumber(long num) {
        if (num == 0) return "";
        return String.format("%,d", num);
    }

    /** HTML 转义 */
    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    // ================== 兼容旧调用（仅传部分参数） ==================
    @Deprecated
    public static void execute(String url, String selectorType,
                                String itemSelector, String titleSelector,
                                String linkSelector, String imageSelector,
                                String timeSelector, String summarySelector,
                                Callback callback) {
        execute(url, selectorType, itemSelector, titleSelector,
                linkSelector, imageSelector, timeSelector, summarySelector,
                null, false, null, null, false, null, null, false, 0, 0, callback);
    }

    @Deprecated
    public static void execute(String url, String selectorType,
                                String itemSelector, String titleSelector,
                                String linkSelector, String imageSelector,
                                String timeSelector, String summarySelector,
                                String headersJson,
                                Callback callback) {
        execute(url, selectorType, itemSelector, titleSelector,
                linkSelector, imageSelector, timeSelector, summarySelector,
                headersJson, false, null, null, false, null, null, false, 0, 0, callback);
    }

    @Deprecated
    public static void debug(String url, String selectorType,
                              String itemSelector, String titleSelector,
                              DebugCallback callback) {
        debug(url, selectorType, itemSelector, titleSelector,
                null, null, null, null, null, false, null, false, null, null, false, 0, callback);
    }

    // ================== 字符串截取工具方法 ==================

    /**
     * 从原始文本中提取开始标记和结束标记之间的内容
     * @param rawBody 原始文本
     * @param startDelimiter 开始标记
     * @param endDelimiter 结束标记
     * @return 标记之间的字符串，如果未找到返回 null
     */
    static String extractBetween(String rawBody, String startDelimiter, String endDelimiter) {
        if (rawBody == null || startDelimiter == null || endDelimiter == null) return null;
        int startIdx = rawBody.indexOf(startDelimiter);
        if (startIdx == -1) return null;
        int contentStart = startIdx + startDelimiter.length();
        int endIdx = rawBody.indexOf(endDelimiter, contentStart);
        if (endIdx == -1) return null;
        return rawBody.substring(contentStart, endIdx);
    }

}
