# Learnings

## [LRN-20250602-001] correction

**Logged**: 2025-06-02
**Priority**: high
**Status**: pending
**Area**: backend

### Summary
不要替换已有稳定工作的网络层实现（Jsoup -> OkHttp），导致爬虫失效

### Details
在 Mymeiri 项目中，将 `CrawlExecutor` 的 HTTP 请求从 `Jsoup.connect()` 改为 `NetworkClient`（OkHttp），虽然理论上行为一致，但导致音频 Tab 爬取失败。

Jsoup 和 OkHttp 在底层实现上有细微差异：
- 默认请求头不同（Accept-Encoding、Connection 等）
- `fetchRawText` 缺少 `.ignoreContentType(true)` 标志
- SSL/TLS 连接方式不同（HttpURLConnection vs OkHttp 自有实现）
- 连接复用策略不同（Jsoup 每次新建 vs OkHttp 连接池复用）

某个网站恰好对其中某个差异敏感，导致返回了不同的响应内容，爬取失败。

### Suggested Action
功能优化应"加新不换旧"——网络层抽底"看似安全实则高危"。
如果确实需要统一网络层，应在确保所有现有网站都不受影响的前提下渐进式迁移。

### Metadata
- Source: correction
- Related Files: `CrawlExecutor.java`
- Tags: network, refactoring, regression

---
