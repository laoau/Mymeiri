package com.mymeiri.rule.executor;

import com.mymeiri.ui.fragment1.NewsItem;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

/**
 * CrawlExecutor 解析逻辑单元测试
 *
 * 使用本地 HTML/JSON 片段验证 CSS / XPath / JSON 三种选择器的提取逻辑，
 * 不依赖真实网络请求。
 */
public class CrawlExecutorTest {

    // ==================== CSS 选择器解析 ====================

    @Test
    public void testCssSelector_standardList() throws Exception {
        String html = "<ul>" +
                      "  <li class='item'>" +
                      "    <h2 class='title'>新闻标题A</h2>" +
                      "    <a href='/detail/123'>详情</a>" +
                      "    <img src='/img/a.jpg' />" +
                      "    <span class='time'>2024-01-01</span>" +
                      "    <p class='summary'>摘要A</p>" +
                      "  </li>" +
                      "  <li class='item'>" +
                      "    <h2 class='title'>新闻标题B</h2>" +
                      "    <a href='/detail/456'>详情</a>" +
                      "    <img src='/img/b.jpg' />" +
                      "    <span class='time'>2024-01-02</span>" +
                      "    <p class='summary'>摘要B</p>" +
                      "  </li>" +
                      "</ul>";

        Document doc = Jsoup.parse(html, "https://example.com/news/");
        List<NewsItem> result = CrawlExecutor.parse(doc, "css",
                "li.item", "h2.title", "a@@href",
                "img@@src", "span.time", "p.summary");

        assertEquals(2, result.size());

        assertEquals("新闻标题A", result.get(0).getTitle());
        assertEquals("https://example.com/detail/123", result.get(0).getDetailUrl());
        assertEquals("https://example.com/img/a.jpg", result.get(0).getImageUrl());
        assertEquals("2024-01-01", result.get(0).getTime());
        assertEquals("摘要A", result.get(0).getSummary());

        assertEquals("新闻标题B", result.get(1).getTitle());
        assertEquals("https://example.com/detail/456", result.get(1).getDetailUrl());
        assertEquals("2024-01-02", result.get(1).getTime());
    }

    @Test
    public void testCssSelector_emptyResult() throws Exception {
        // 选择器不匹配时应返回空列表，而非崩溃
        String html = "<div>no items here</div>";
        Document doc = Jsoup.parse(html);
        List<NewsItem> result = CrawlExecutor.parseByCss(doc, "li.item",
                "h2.title", "a", null, null, null);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    public void testCssSelector_lazyLoadedImage() throws Exception {
        // 测试 data-src 等懒加载属性
        String html = "<ul>" +
                      "  <li class='item'>" +
                      "    <h2 class='title'>懒加载图片</h2>" +
                      "    <a href='/p/1'>链接</a>" +
                      "    <img data-src='/img/lazy.jpg' />" +
                      "  </li>" +
                      "</ul>";

        Document doc = Jsoup.parse(html, "https://example.com/");
        List<NewsItem> result = CrawlExecutor.parseByCss(doc, "li.item",
                "h2.title", "a", "img", null, null);

        assertEquals(1, result.size());
        // img 未指定 @@attr → 自动尝试多种属性，包含 data-src
        // 得到 /img/lazy.jpg，resolveUrl 后为完整 URL
        assertEquals("https://example.com/img/lazy.jpg", result.get(0).getImageUrl());
    }

    @Test
    public void testCssSelector_multiFieldConcat() throws Exception {
        // 测试 || 多字段拼接
        String html = "<div class='item'>" +
                      "  <span class='date'>2024-01</span>" +
                      "  <span class='day'>15</span>" +
                      "  <h2 class='t'>标题</h2>" +
                      "  <a href='/p/1'>链接</a>" +
                      "</div>";

        Document doc = Jsoup.parse(html, "https://example.com/");
        List<NewsItem> result = CrawlExecutor.parseByCss(doc, "div.item",
                "h2.t", "a@@href", null,
                "span.date||-||span.day", null);

        assertEquals(1, result.size());
        assertEquals("2024-01-15", result.get(0).getTime());
    }

    // ==================== XPath 选择器解析 ====================

    @Test
    public void testXpathSelector_basic() throws Exception {
        String html = "<div class='news-list'>" +
                      "  <article><h1>头条</h1><a href='/p/1'>详情</a></article>" +
                      "  <article><h1>第二条</h1><a href='/p/2'>详情</a></article>" +
                      "</div>";

        Document doc = Jsoup.parse(html, "https://example.com/");
        List<NewsItem> result = CrawlExecutor.parse(doc, "xpath",
                "//article", ".//h1", ".//a/@href",
                null, null, null);

        assertEquals(2, result.size());
        assertEquals("头条", result.get(0).getTitle());
        assertEquals("https://example.com/p/1", result.get(0).getDetailUrl());
        assertEquals("第二条", result.get(1).getTitle());
    }

    @Test
    public void testXpathSelector_emptyResult() throws Exception {
        String html = "<div>empty</div>";
        Document doc = Jsoup.parse(html);
        List<NewsItem> result = CrawlExecutor.parseByXpath(doc, "",
                "//article", ".//h1", ".//a", null, null, null);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    // ==================== JSON 路径解析 ====================

    @Test
    public void testJsonSelector_basicArray() throws Exception {
        String json = "[{\"title\":\"新闻1\",\"url\":\"/a\"}," +
                      " {\"title\":\"新闻2\",\"url\":\"/b\"}]";

        List<NewsItem> result = CrawlExecutor.parseByJson(json, "",
                "$", "title", "url", null, null, null);

        assertEquals(2, result.size());
        assertEquals("新闻1", result.get(0).getTitle());
        assertEquals("/a", result.get(0).getDetailUrl());
    }

    @Test
    public void testJsonSelector_nestedPath() throws Exception {
        String json = "{\"data\":{\"list\":[" +
                      "  {\"title_info\":{\"text\":\"嵌套标题1\"},\"link\":\"/1\"}," +
                      "  {\"title_info\":{\"text\":\"嵌套标题2\"},\"link\":\"/2\"}" +
                      "]}}";

        List<NewsItem> result = CrawlExecutor.parseByJson(json, "",
                "data.list", "title_info.text", "link", null, null, null);

        assertEquals(2, result.size());
        assertEquals("嵌套标题1", result.get(0).getTitle());
    }

    @Test
    public void testJsonSelector_withIndex() throws Exception {
        String json = "{\"articles\":[" +
                      "  {\"name\":\"A\",\"href\":\"/a\"}," +
                      "  {\"name\":\"B\",\"href\":\"/b\"}" +
                      "]}";

        // 取第一篇
        List<NewsItem> result = CrawlExecutor.parseByJson(json, "",
                "articles[0]", "name", "href", null, null, null);

        assertEquals(1, result.size());
        assertEquals("A", result.get(0).getTitle());
    }

    @Test
    public void testJsonSelector_emptyArray() throws Exception {
        String json = "[]";
        List<NewsItem> result = CrawlExecutor.parseByJson(json, "",
                "$", "title", "url", null, null, null);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    // ==================== CSS + JSON 混合解析 ====================

    @Test
    public void testCssThenJson_basic() throws Exception {
        String html = "<html><body>" +
                      "<script id='data'>" +
                      "[{\"title\":\"混合1\",\"link\":\"/m1\"}," +
                      " {\"title\":\"混合2\",\"link\":\"/m2\"}]" +
                      "</script>" +
                      "</body></html>";

        List<NewsItem> result = CrawlExecutor.parseByCssThenJson(html, "",
                "script#data", "title", "link", null, null, null, null);

        assertEquals(2, result.size());
        assertEquals("混合1", result.get(0).getTitle());
    }

    // ==================== 工具方法测试 ====================

    @Test
    public void testResolveUrl() {
        assertEquals("https://example.com/article/1",
                CrawlExecutor.resolveUrl("https://example.com/news/", "/article/1"));

        assertEquals("https://other.com/page",
                CrawlExecutor.resolveUrl("https://example.com/", "https://other.com/page"));

        assertEquals("https://example.com/news/article/1",
                CrawlExecutor.resolveUrl("https://example.com/news/", "article/1"));

        // null/空安全：baseUri 为 null 时返回 url 本身
        assertEquals("/path", CrawlExecutor.resolveUrl(null, "/path"));
        // url 为 null 时返回 null
        assertNull(CrawlExecutor.resolveUrl("https://ex.com", null));
    }

    @Test
    public void testParseSelectorAttr() {
        String[] r1 = CrawlExecutor.parseSelectorAttr("a@@href");
        assertEquals("a", r1[0]);
        assertEquals("href", r1[1]);

        String[] r2 = CrawlExecutor.parseSelectorAttr("h2.title");
        assertEquals("h2.title", r2[0]);
        assertEquals("", r2[1]);

        String[] r3 = CrawlExecutor.parseSelectorAttr("");
        assertEquals("", r3[0]);
        assertEquals("", r3[1]);
    }

    @Test
    public void testParseHeaders() {
        assertNull(CrawlExecutor.parseHeaders(null));
        assertNull(CrawlExecutor.parseHeaders(""));

        String json = "{\"Referer\":\"https://ref.com\",\"Cookie\":\"session=abc\"}";
        java.util.Map<String, String> headers = CrawlExecutor.parseHeaders(json);
        assertNotNull(headers);
        assertEquals("https://ref.com", headers.get("Referer"));
        assertEquals("session=abc", headers.get("Cookie"));
    }

    // ==================== 边界情况 ====================

    @Test
    public void testCssSelector_singleItem() throws Exception {
        // 只有一条新闻
        String html = "<div class='item'><h2>唯一</h2><a href='/u'>链接</a></div>";
        Document doc = Jsoup.parse(html);
        List<NewsItem> result = CrawlExecutor.parseByCss(doc, "div.item",
                "h2", "a@@href", null, null, null);

        assertEquals(1, result.size());
        assertEquals("唯一", result.get(0).getTitle());
    }

    @Test
    public void testNavigateToJsonArray() throws Exception {
        String json = "{\"a\":{\"b\":[1,2,3]}}";
        com.google.gson.JsonElement root = com.google.gson.JsonParser.parseString(json);

        com.google.gson.JsonArray arr = CrawlExecutor.navigateToJsonArray(root, "a.b");
        assertEquals(3, arr.size());
        assertEquals(1, arr.get(0).getAsInt());
    }

    @Test
    public void testNavigateToJsonString() throws Exception {
        String json = "{\"user\":{\"name\":\"Tom\"}}";
        com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(json).getAsJsonObject();

        String name = CrawlExecutor.navigateToJsonString(obj, "user.name");
        assertEquals("Tom", name);

        // 不存在的路径返回空字符串
        String missing = CrawlExecutor.navigateToJsonString(obj, "user.age");
        assertEquals("", missing);
    }
}
