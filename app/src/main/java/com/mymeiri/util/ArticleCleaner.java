package com.mymeiri.util;

import android.text.TextUtils;

import com.mymeiri.util.AppLogger;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 文章阅读模式 - 用 Jsoup 抓取网页、剥离杂乱元素、提取正文
 * 输出干净的自适应 HTML，适合在 WebView 中沉浸式阅读
 */
public class ArticleCleaner {

    private static final String TAG = "ArticleCleaner";

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    /**
     * 异步获取并清理文章
     * @param url      文章 URL
     * @param callback 清理完成回调
     */
    public static void fetchAndClean(String url, Callback callback) {
        executor.execute(() -> {
            try {
                // 1. 抓取网页（使用统一网络客户端）
                Document doc = NetworkClient.getInstance().getDocument(url, null);

                // 2. 清理无用元素
                cleanUnwantedElements(doc);

                // 3. 提取正文
                String title = extractTitle(doc);
                Element content = extractContent(doc);
                String bodyHtml = content != null ? content.html() : doc.body().html();

                // 4. 清洗正文 HTML（参照 Mynews 做法）
                //    去掉 img 标签中固定宽高和 style，否则 CSS max-width 会被覆盖
                bodyHtml = cleanImageAttributes(bodyHtml);

                // 5. 构建干净的文章 HTML
                String articleHtml = buildArticleHtml(title, bodyHtml, url);

                callback.onSuccess(articleHtml);
            } catch (Exception e) {
                AppLogger.e(TAG, "抓取/清理失败: " + url, e);
                callback.onError(e.getMessage());
            }
        });
    }

    /** 清理结果回调 */
    public interface Callback {
        void onSuccess(String cleanHtml);
        void onError(String errorMessage);
    }

    // ==================== 清理 ====================

    /** 移除网页中与正文无关的元素 */
    private static void cleanUnwantedElements(Document doc) {
        // 按标签移除（保留 iframe 用于视频嵌入，正文提取自然会过滤掉广告 iframe）
        doc.select("nav, footer, aside, script, style, noscript, form").remove();

        // 只清理明确是广告的 iframe（尺寸太小、ad 相关）
        // 注：Jsoup CSS 选择器不支持 < > 比较运算符，尺寸过滤需要用 Java 代码
        doc.select("iframe[src*=ads], iframe[src*=ad-], iframe[src*=doubleclick]").remove();
        doc.select("iframe[class*=ad], iframe[id*=ad]").remove();
        // 手动过滤太小（可能为广告）的 iframe
        for (Element iframe : doc.select("iframe")) {
            String w = iframe.attr("width");
            String h = iframe.attr("height");
            try {
                if ((!w.isEmpty() && Integer.parseInt(w) < 300) ||
                    (!h.isEmpty() && Integer.parseInt(h) < 200)) {
                    iframe.remove();
                }
            } catch (NumberFormatException e) {
                AppLogger.w(TAG, "iframe 尺寸解析失败: w=" + w + " h=" + h, e);
            }
        }

        // 按常见 ID 移除
        String[] unwantedIds = {
                "nav", "navbar", "navigation", "nav-bar", "navBar",
                "sidebar", "side-bar", "sideBar",
                "footer", "footer-content", "foot",
                "ad", "ads", "advertisement", "ad-container", "ad-wrap",
                "related-posts", "related_articles", "recommend",
                "comments", "comment", "disqus_thread",
                "share", "share-bar", "social-share",
                "top-bar", "bottom-bar",
                "overlay", "popup", "modal"
        };
        for (String id : unwantedIds) {
            doc.select("#" + id).remove();
        }

        // 按常见 class 移除
        String[] unwantedClasses = {
                "nav", "navbar", "navigation", "nav-bar",
                "sidebar", "side-bar", "side",
                "footer", "copyright",
                "ad", "ads", "advertisement", "ad-container", "ad-wrap", "banner",
                "related-posts", "related_articles", "recommend", "recommended",
                "comments", "comment", "comment-area",
                "share", "share-bar", "social-share",
                "breadcrumb", "breadcrumbs",
                "top-bar", "bottom-bar", "header-bar",
                "overlay", "popup", "modal", "mask",
                "hidden", "hide", "invisible"
        };
        for (String cls : unwantedClasses) {
            doc.select("." + cls).remove();
        }

        // 移除隐藏元素
        doc.select("[style~=display:\\s*none]").remove();
        doc.select("[style~=visibility:\\s*hidden]").remove();
        doc.select("[hidden]").remove();

        // 给正文中的 iframe 包上响应式容器（方便 CSS 控制宽高比）
        wrapVideoIframes(doc);
    }

    /** 给视频 iframe 包一层响应式容器 */
    private static void wrapVideoIframes(Document doc) {
        for (Element iframe : doc.select("iframe")) {
            // 跳过已包裹的
            if (iframe.parent() != null && iframe.parent().hasClass("video-wrapper")) continue;
            Element wrapper = new Element("div").addClass("video-wrapper");
            iframe.before(wrapper);       // 在 iframe 前插入容器
            wrapper.appendChild(iframe);  // 把 iframe 移入容器
        }
    }

    // ==================== 提取标题 ====================

    /** 提取文章标题 */
    private static String extractTitle(Document doc) {
        // 优先取 og:title
        String ogTitle = doc.select("meta[property=og:title]").attr("content");
        if (!TextUtils.isEmpty(ogTitle)) return ogTitle;

        // 其次取 h1
        Element h1 = doc.selectFirst("h1");
        if (h1 != null && !h1.text().isEmpty()) return h1.text();

        // 最后取 title 标签
        return doc.title();
    }

    // ==================== 提取正文 ====================

    /** 尝试提取文章正文区域 */
    private static Element extractContent(Document doc) {
        // 优先取 article 标签
        Element article = doc.selectFirst("article");
        if (article != null && article.text().length() > 100) return article;

        // 常见文章内容容器
        String[] contentSelectors = {
                ".article-content", ".article_content",
                ".post-content", ".post_content",
                ".entry-content", ".entry_content",
                ".content-body",
                ".article-body",
                ".news-content", ".news_content",
                ".detail-content", ".detail_content",
                ".main-content", ".main_content",
                "#article", "#content", "#main",
                ".content", ".main",
                "[itemprop=articleBody]",
                ".richtext", ".rich-content",
                // 中文新闻站点常见选择器
                ".article-detail", ".detail-article",
                ".news-article", ".news-detail",
                "#detail", ".page-content",
                ".detail-wrap", ".detail-main",
                ".arc-body", ".article-con",
                ".text-content", ".text-detail",
                ".left-content", ".main-left",
                "#article-content", "#news-content",
                ".article-main", ".news-main",
                ".con-text", ".txt-content",
                ".article-text", ".news-text"
        };
        for (String sel : contentSelectors) {
            Element content = doc.selectFirst(sel);
            if (content != null && content.text().length() > 100) return content;
        }

        // 兜底：取 body 内最长的文本块
        return findLargestContentBlock(doc);
    }

    /** 查找 body 内文本最长的块级容器 */
    private static Element findLargestContentBlock(Document doc) {
        Element body = doc.body();
        if (body == null) return null;

        Element best = body;
        int maxLen = 0;
        Elements candidates = body.children();
        for (Element child : candidates) {
            int len = child.text().length();
            if (len > maxLen) {
                maxLen = len;
                best = child;
            }
        }
        // 如果最大块文本太少，返回 body
        return maxLen > 200 ? best : body;
    }

    // ==================== 构建 HTML ====================

    /** 构建带排版的干净文章 HTML */
    public static String buildArticleHtml(String title, String bodyHtml, String baseUrl) {
        return "<!DOCTYPE html>" +
               "<html><head><meta charset='utf-8'>" +
               "<meta name='viewport' content='width=device-width, initial-scale=1.0, " +
               "maximum-scale=5.0, user-scalable=yes'>" +
               "<style>" +
               // === 基础重置 ===
               "*, *::before, *::after { margin: 0; padding: 0; box-sizing: border-box; }" +
               "html { -webkit-text-size-adjust: 100%; }" +

               // === 正文容器（限制最大宽度，大屏居中） ===
               "body {" +
               "  font-family: -apple-system, 'Noto Sans SC', 'PingFang SC', " +
               "               'Microsoft YaHei', sans-serif;" +
               "  font-size: 17px;" +
               "  line-height: 1.8;" +
               "  color: #1c1b1f;" +
               "  background: #ffffff;" +
               "  padding: 0;" +
               "  word-wrap: break-word;" +
               "  overflow-wrap: break-word;" +
               "}" +
               ".article-wrap {" +
               "  max-width: 700px;" +
               "  margin: 0 auto;" +
               "  padding: 16px 20px 48px;" +
               "}" +

               // === 文章标题 ===
               "h1.article-title {" +
               "  font-size: 22px;" +
               "  font-weight: bold;" +
               "  line-height: 1.4;" +
               "  margin-bottom: 16px;" +
               "  padding-bottom: 12px;" +
               "  border-bottom: 1px solid #e8e8e8;" +
               "}" +

               // === 正文排版 ===
               ".article-body { font-size: inherit; }" +
               ".article-body p { margin: 14px 0; }" +
               ".article-body a { color: #66BB6A; text-decoration: none; }" +
               ".article-body a:active { opacity: 0.7; }" +

               // === 图片：自适应，不过大不过小 ===
               ".article-body img {" +
               "  max-width: 100%;" +
               "  width: auto;" +
               "  height: auto;" +
               "  display: block;" +
               "  margin: 16px auto;" +
               "  border-radius: 8px;" +
               "}" +
               // 小图片不拉伸，居中显示
               ".article-body img[width] {" +
               "  max-width: 100%;" +
               "  width: auto;" +
               "  height: auto;" +
               "}" +
               // figure 包裹的图片组
               ".article-body figure {" +
               "  margin: 20px 0;" +
               "  text-align: center;" +
               "}" +
               ".article-body figure img {" +
               "  margin: 0 auto;" +
               "}" +
               ".article-body figcaption {" +
               "  font-size: 13px;" +
               "  color: #9e9e9e;" +
               "  margin-top: 6px;" +
               "  text-align: center;" +
               "}" +

               // === 视频（video 标签） ===
               ".article-body video {" +
               "  max-width: 100%;" +
               "  width: 100%;" +
               "  height: auto;" +
               "  display: block;" +
               "  margin: 16px auto;" +
               "  border-radius: 8px;" +
               "  background: #000;" +
               "}" +

               // === 嵌入式视频（iframe 来自 YouTube/Bilibili 等） ===
               ".article-body .video-wrapper {" +
               "  position: relative;" +
               "  width: 100%;" +
               "  padding-bottom: 56.25%;" +  // 16:9 宽高比
               "  margin: 16px 0;" +
               "  border-radius: 8px;" +
               "  overflow: hidden;" +
               "  background: #000;" +
               "}" +
               ".article-body .video-wrapper iframe {" +
               "  position: absolute;" +
               "  top: 0; left: 0;" +
               "  width: 100%;" +
               "  height: 100%;" +
               "  border: 0;" +
               "}" +

               // === 引用 ===
               ".article-body blockquote {" +
               "  border-left: 4px solid #1565C0;" +
               "  padding: 8px 16px;" +
               "  margin: 16px 0;" +
               "  background: #f5faf5;" +
               "  color: #49454f;" +
               "}" +
               ".article-body blockquote p { margin: 4px 0; }" +

               // === 标题 ===
               ".article-body h2 { font-size: 20px; margin: 24px 0 8px; }" +
               ".article-body h3 { font-size: 18px; margin: 20px 0 6px; }" +
               ".article-body h4 { font-size: 16px; margin: 16px 0 4px; }" +

               // === 列表 ===
               ".article-body ul, .article-body ol {" +
               "  padding-left: 24px;" +
               "  margin: 12px 0;" +
               "}" +
               ".article-body li { margin: 4px 0; }" +

               // === 表格：横屏可滚动 ===
               ".article-body .table-wrap {" +
               "  width: 100%;" +
               "  overflow-x: auto;" +
               "  -webkit-overflow-scrolling: touch;" +
               "  margin: 16px 0;" +
               "}" +
               ".article-body table {" +
               "  min-width: 100%;" +
               "  border-collapse: collapse;" +
               "  white-space: nowrap;" +
               "}" +
               ".article-body th, .article-body td {" +
               "  border: 1px solid #e0e0e0;" +
               "  padding: 8px 12px;" +
               "  text-align: left;" +
               "  font-size: 15px;" +
               "}" +
               ".article-body th {" +
               "  background: #f1f8e9;" +
               "  font-weight: bold;" +
               "}" +

               // === 代码 ===
               ".article-body pre {" +
               "  background: #f5f5f5;" +
               "  padding: 16px;" +
               "  border-radius: 8px;" +
               "  overflow-x: auto;" +
               "  font-size: 14px;" +
               "  line-height: 1.5;" +
               "  margin: 16px 0;" +
               "}" +
               ".article-body code {" +
               "  font-family: 'SF Mono', 'Fira Code', monospace;" +
               "  font-size: 14px;" +
               "  background: #f5f5f5;" +
               "  padding: 2px 6px;" +
               "  border-radius: 4px;" +
               "}" +
               ".article-body pre code {" +
               "  background: none;" +
               "  padding: 0;" +
               "}" +

               // === 水平线 ===
               ".article-body hr {" +
               "  border: none;" +
               "  border-top: 1px solid #e8e8e8;" +
               "  margin: 24px 0;" +
               "}" +

               // === 底部原文链接 ===


               // === 暗色模式 ===
               "@media (prefers-color-scheme: dark) {" +
               "  body { background: #1a1c1e; color: #e3e2e6; }" +
               "  .article-wrap { background: #1a1c1e; }" +
               "  h1.article-title { border-bottom-color: #2c2e30; }" +
               "  blockquote { border-left-color: #00695C; background: #1e2022; color: #cac4d0; }" +
               "  th { background: #2c2e30; }" +
               "  th, td { border-color: #44474f; }" +
               "  pre, code { background: #2c2e30; }" +
               "  a { color: #42A5F5; }" +
               "  img { opacity: 0.9; }" +
               "  .article-body figcaption { color: #938f99; }" +
               "  hr { border-top-color: #2c2e30; }" +

               "}" +
               "</style></head><body>" +
               "<div class='article-wrap'>" +
               (title != null && !title.isEmpty() ? "<h1 class='article-title'>" + escapeHtml(title) + "</h1>" : "") +
               "<div class='article-body'>" + wrapTables(bodyHtml) + "</div>" +

               "</div></body></html>";
    }

    /** 将 table 包上一层水平滚动容器 */
    private static String wrapTables(String html) {
        // 给 <table> 标签包上 .table-wrap（简单字符串替换，标签内无嵌套 table 时有效）
        return html.replaceAll("<table", "<div class='table-wrap'><table")
                   .replaceAll("</table>", "</table></div>");
    }

    /** 简单的 HTML 转义 */
    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /**
     * 清洗 img 标签中的固定尺寸属性 —— 参照 Mynews 做法
     * 去掉 width="" / height="" / style="width:...;height:..."
     * 否则硬编码尺寸会覆盖 CSS 的 max-width:100%，图片可能撑出屏幕
     */
    public static String cleanImageAttributes(String html) {
        if (html == null || html.isEmpty()) return html;
        // 去掉 width 和 height 属性
        html = html.replaceAll("(?i)(<img[^>]*?)\\s+(?:width|height)\\s*=\\s*\"[^\"]*\"", "$1");
        // 运行两次：width 和 height 都存在时，去掉一个后位置变了再匹配第二个
        html = html.replaceAll("(?i)(<img[^>]*?)\\s+(?:width|height)\\s*=\\s*\"[^\"]*\"", "$1");
        // 去掉 style 属性中的固定尺寸
        html = html.replaceAll("(?i)(<img[^>]*?)\\s+style\\s*=\\s*\"[^\"]*\"", "$1");
        return html;
    }
}
