# Mymeiri — Android 新闻爬虫 App

Mymeiri 是一个 Android 新闻聚合 App，通过可配置的爬虫规则从网页或 API 抓取新闻，支持列表浏览、阅读模式、视频播放。

## 快速开始

1. **克隆项目**，用 AndroidIDE（或 Android Studio）打开
2. **添加爬虫规则**：在 App 内点击右上角菜单 → 规则管理 → + 新建
3. **配置选择器**：填写目标 URL 和选择器字段
4. **调试**：点击"调试选择器"验证规则是否生效
5. **浏览**：返回首页下拉刷新即可看到抓取的新闻

## 爬虫规则配置

每条爬虫规则定义如何从一个网页或 API 接口中提取新闻列表。一个完整的规则包含：

| 字段 | 必填 | 说明 |
|------|------|------|
| 规则名称 | 是 | 在列表中显示的名称 |
| 目标网址 | 是 | 要抓取的网页 URL |
| 列表项选择器 | 是 | 选取每条新闻的外层容器 |
| 标题选择器 | 是 | 在列表项内提取标题 |
| 链接选择器 | 是 | 在列表项内提取详情页链接 |
| 图片选择器 | 否 | 提取图片地址 |
| 时间选择器 | 否 | 提取发布时间 |
| 摘要选择器 | 否 | 提取内容摘要 |
| 目标 Tab | 否 | 存入首页的哪个标签页 |

### 三种选择器类型

新建规则时可根据页面结构自由切换：

| 类型 | 适用场景 | 示例 |
|------|----------|------|
| **CSS 选择器** | 标准 HTML 网页 | `.news-item > h2 a` |
| **XPath** | 结构复杂的 HTML | `.//div[@class='item']` |
| **JSON 路径** | API 接口返回的 JSON | `data.list[0].title` |

### CSS 选择器

使用 Jsoup 标准 CSS selector 语法：

```css
itemSelector:  .news-list > .item
titleSelector: h2.title a           /* 取文本 */
linkSelector:  h2.title a           /* 取 href */
imageSelector: img                  /* 自动回退懒加载属性 */
timeSelector:  .time
summarySelector: .desc
```

**`@@属性名` 语法** — 指定提取特定属性：

```css
img@@data-src        /* 取 data-src 属性 */
a@@data-url          /* 取 data-url 属性 */
.cover@@style        /* 取 style 属性 */
.title@@html         /* 取 innerHTML */
```

图片选择器不指定 `@@` 时，自动按以下顺序回退：
`abs:src → src → data-src → data-original → data-lazy-src → data-original-src → data-actualsrc`

### XPath 选择器

建议列标题/链接等子选择器用 `.//` 相对路径，仅在当前列表项内查找：

```
itemSelector:  //li[@class='post']
titleSelector: .//a/h2
linkSelector:  .//a/@href
imageSelector: .//img/@src
timeSelector:  .//em
```

所有选择器类型均支持任意属性提取，XPath 中用 `@属性名`。

### JSON 路径选择器

适用于 API 接口，用点号路径导航：

```json
{
  "data": {
    "items": [
      { "title": "新闻1", "url": "/a/1", "cover": "https://..." }
    ]
  }
}
```

```
itemSelector:  data.items
titleSelector: title
linkSelector:  url
imageSelector: cover
```

数组中的嵌套字段：`authors[0].name`
中间数组不加下标会展开合并：`data.modules.radios`

---

## 详情页配置

在爬虫规则编辑弹窗底部的 **「详情页配置」** 区，控制点击新闻后如何提取内容。

| 字段 | 说明 | 效果 |
|------|------|------|
| 正文选择器 | 提取文章正文的 HTML | 阅读模式展示纯净文章 |
| 标题选择器 | 提取文章标题（可选） | 显示在顶栏 |
| 时间选择器 | 提取发布时间（可选） | — |
| 图片选择器 | 提取封面图（可选） | — |
| **视频选择器** | **提取视频播放地址** | **直接播放视频** |
| 选择器类型 | 详情页专用的 CSS / XPath / JSON 切换 | 独立于列表页选择器类型 |

### 视频提取

配置视频选择器后，点击新闻会优先提取视频地址播放：

```
视频选择器: video@@src
视频选择器: iframe@@src
视频选择器: .video-box@@data-url
```

不写 `@@` 时自动回退：`src → href → data-src → data-url → data-video → text()`

### 降级机制

| 情况 | 行为 |
|------|------|
| 有 video 选择器 + 提取成功 | 播放视频 |
| 有 video 选择器 + 提取失败 | 降级为正文提取（阅读模式） |
| 无 video 选择器 + 有正文选择器 | 按选择器提取正文 |
| 无 video 选择器 + 无正文选择器 | ArticleCleaner 自动检测正文 |
| URL 直接是 .mp4/.m3u8 等 | 直接播放，不爬取详情页 |

### 详情页 JSON 模式

详情页选择器切换到 JSON 后，用点号路径提取：

```
正文选择器: data.content
标题选择器: data.title_info.text
```

配合 **字符串截取** 可处理内嵌 JSON 数据（如 `window.__INITIAL_STATE__=...`）：

```
开始标记: window.__INITIAL_STATE__=
结束标记: ;(function
选择器类型: JSON
正文选择器: videoInfo.title
```

---

## B站视频播放（特殊内置逻辑）

URL 包含 `bilibili.com/video/` 时自动触发内置流程：

1. 提取 BVID（BV 号）或 AID
2. view API 获取 cid
3. playurl API 获取 MP4 地址
4. 启动 `AudioPlayerActivity` 播放

---

## 技术栈

- **语言**: Java
- **架构**: MVVM（Fragment + ViewModel + Repository）
- **网络**: OkHttp 单例（`NetworkClient`）
- **图片**: Glide
- **爬虫引擎**: `CrawlExecutor`（支持 CSS/XPath/JSON 选择器）
- **规则存储**: SharedPreferences（Gson 序列化）
- **详情页跳转**: `ContentTypeUtil.openUrl()` 统一入口

---

## 详细文档

- [爬虫规则完整指南](CRAWLER_RULES_GUIDE.md) — 选择器语法、调试方法、常见问题
- [详情页规则完整指南](DETAIL_PAGE_GUIDE.md) — 正文提取、视频配置、降级机制、实战示例

---

## 许可证

Apache 2.0
