# Mymeiri 爬虫规则使用指南

## 目录

1. [概述](#1-概述)
2. [通用配置](#2-通用配置)
3. [CSS 选择器](#3-css-选择器)
4. [XPath 选择器](#4-xpath-选择器)
5. [JSON 路径](#5-json-路径)
6. [调试功能](#6-调试功能)
7. [常见问题排查](#7-常见问题排查)

---

## 1. 概述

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
| 目标Tab | 否 | 存入首页的哪个标签页 |

支持三种选择器类型，创建规则时可自由切换：

- **CSS 选择器** — 适用于标准 HTML 网页
- **XPath** — 适用于结构复杂的 HTML 网页
- **JSON 路径** — 适用于 API 接口返回的 JSON 数据

---

## 2. 通用配置

### 2.1 目标 URL

直接填写网页或 API 的完整地址：

```
https://example.com/news
https://api.example.com/v1/articles
```

### 2.2 目标 Tab

抓取的新闻会出现在首页的对应标签页中。多个规则可以使用同一个 Tab 名称，它们的数据会合并到同一个标签页。

例如：两个规则的目标 Tab 都填"推荐"，首页就会有一个"推荐"标签页显示两个规则的抓取结果。

### 2.3 自定义请求头

JSON 格式，用于设置额外的 HTTP 请求头，常用于绕过反爬或设置 Referer：

```json
{"User-Agent":"Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36","Referer":"https://example.com","Cookie":"session=abc123"}
```

新建规则时会自动填入默认 User-Agent。

### 2.4 选择器类型

通过 CSS / XPath / JSON 路径 三个 RadioButton 切换，切换后下方的帮助示例会自动更新。

---

## 3. CSS 选择器

适用于标准 HTML 结构页面。使用 Jsoup 库解析。

### 3.1 基本语法

CSS 选择器直接写标准的 CSS selector 语法：

| 写法 | 含义 | 示例 |
|------|------|------|
| `.class` | class 选择器 | `.news-item` |
| `#id` | ID 选择器 | `#main` |
| `tag` | 标签选择器 | `div`, `a`, `img` |
| `parent > child` | 直接子元素 | `ul > li` |
| `parent child` | 后代元素 | `.list .item` |
| `tag[attr]` | 属性选择器 | `a[href]` |
| `tag[attr=val]` | 属性值匹配 | `div[class=item]` |
| `sel1, sel2` | 组合选择器 | `h2.title, h3.entry-title` |

更多选择器语法参考 Jsoup 文档（支持大部分 CSS 选择器）。

### 3.2 默认提取行为

不写 `@@` 时的默认行为：

| 选择器 | 默认提取 |
|--------|---------|
| 标题选择器 | `text()` — 纯文本 |
| 链接选择器 | `abs:href` → `href` — 链接地址 |
| 图片选择器 | `abs:src` → `src` → 懒加载属性回退 |
| 时间选择器 | `text()` — 纯文本 |
| 摘要选择器 | `text()` — 纯文本 |

### 3.3 进阶语法：@@ 属性/模式指定

在 CSS 选择器后加 `@@` 可以指定提取方式：

```
selector@@attribute
```

#### 提取指定属性

```css
/* 默认提取 href */
a

/* 提取 data-url 属性 */
a@@data-url

/* 提取 data-src（懒加载图片） */
img@@data-src

/* 提取 data-time（某些网站时间存在 data 属性里） */
span@@data-time

/* 从 div 的 style 属性中提取背景图 */
div.cover@@style

/* 提取 title 属性（鼠标悬停提示） */
a@@title
```

#### 提取 innerHTML

```
selector@@html
```

```css
/* 取元素的 innerHTML（包含子标签） */
.rich-content@@html
```

#### 完整示例

```css
/* 场景：列表中的每个 a 标签，链接存在 data-url 里 */
itemSelector: .news-item
titleSelector: h2.title          ← 取.text()
linkSelector: a@@data-url       ← 取 data-url 属性
imageSelector: img@@data-src    ← 取 data-src 属性
timeSelector: span.date         ← 取.text()
summarySelector: p.desc@@html   ← 取 innerHTML
```

### 3.4 懒加载图片自动回退

图片选择器不指定 `@@` 时，按以下顺序自动尝试：

```
abs:src → src → data-src → data-original → data-lazy-src → data-original-src → data-actualsrc
```

这覆盖了大多数网站的懒加载方案。如果还是不生效，可以手动指定：

```
img@@data-original
```

### 3.5 URL 自动拼接

链接和图片的提取结果如果是相对路径（如 `/article/123`），会自动拼接成绝对 URL（如 `https://example.com/article/123`）。

### 3.6 常见场景示例

#### 场景一：标准新闻列表

```html
<div class="news-list">
  <div class="item">
    <h2 class="title"><a href="/article/1">新闻标题</a></h2>
    <img src="https://example.com/img/1.jpg">
    <span class="time">2024-01-01</span>
    <p class="desc">新闻摘要内容</p>
  </div>
  ...
</div>
```

```
itemSelector: .news-list > .item
titleSelector: h2.title a       ← 取 h2.title 下 a 标签的 text()
linkSelector: h2.title a        ← 取 h2.title 下 a 标签的 href
imageSelector: img
timeSelector: .time
summarySelector: .desc
```

#### 场景二：属性存数据的懒加载页面

```html
<div class="feed-item" data-url="/article/2">
  <img class="lazy" data-src="https://example.com/img/2.jpg">
  <div class="info">
    <h3>标题文本</h3>
    <span data-time="2024-01-02">2天前</span>
  </div>
</div>
```

```
itemSelector: .feed-item
titleSelector: .info h3
linkSelector: @@data-url        ← 从 item 本身取 data-url！
imageSelector: img.lazy@@data-src
timeSelector: span@@data-time
```

> 注意：`itemSelector` 匹配到的元素本身也可以作为选择器上下文。如果链接存在列表项容器上，链接选择器可以直接写 `@@data-url`（选择器部分留空取当前列表项）。

#### 场景三：分页加载更多

CSS 模式本身处理的是单页，需要配合规则中配置的 URL 来翻页（将 URL 指向具体的分页地址）。

---

## 4. XPath 选择器

适用于结构复杂的 HTML，或需要精确定位元素的场景。

### 4.1 基本语法

| 写法 | 含义 | 示例 |
|------|------|------|
| `//tag` | 文档中所有 tag | `//div` |
| `//tag[@class='val']` | class 匹配 | `//div[@class='item']` |
| `//tag[@attr='val']` | 任意属性匹配 | `//a[@data-id='123']` |
| `.//tag` | 相对路径（相对于当前列表项） | `.//h2` |
| `tag1/tag2` | 路径层级 | `div/span/a` |
| `//tag[N]` | 取第 N 个 | `(//div)[1]` |
| `@attr` | 属性提取 | `@href`, `@src`, `@data-url` |

### 4.2 标题/时间/摘要 — 取文本

直接用相对路径取元素的文本：

```
.//h2[@class='title']    ← 取 h2 的文本
.//span[@class='time']   ← 取时间文本
.//p[@class='desc']      ← 取摘要文本
```

### 4.3 链接/图片 — 取属性

用 `@属性名` 提取属性值：

```
.//a/@href               ← 取链接 href
.//a/@data-url           ← 取 data-url
.//img/@src              ← 取图片 src
.//img/@data-src         ← 取懒加载图片
.//img/@data-original    ← 取懒加载图片（另一种）
```

> XPath 模式下支持任意属性提取，`@` 后面写什么属性名就取什么。

### 4.4 相对路径 vs 绝对路径

- **绝对路径**：以 `/` 或 `//` 开头，从文档根部开始查找
  - `//div[@class='item']` — 整个文档中查找
- **相对路径**：以 `.//` 开头，在当前列表项内查找
  - `.//h2[@class='title']` — 只在当前列表项内查找

**所有子选择器（标题、链接等）都建议使用 `.//` 相对路径**，这样只在当前列表项范围内查找，不会匹配到外部元素。

### 4.5 常见场景示例

#### 场景一：标准列表

```html
<ul>
  <li class="post">
    <a href="/p/1"><h2>标题一</h2></a>
    <img src="/img/1.jpg">
    <em>2024-01-01</em>
  </li>
</ul>
```

```
itemSelector: //li[@class='post']
titleSelector: .//a/h2
linkSelector: .//a/@href
imageSelector: .//img/@src
timeSelector: .//em
```

#### 场景二：精确位置 + 懒加载

```
itemSelector: (//div[@class='list'])[1]//div[@class='card']
titleSelector: .//h3
linkSelector: .//a/@data-url
imageSelector: .//img/@data-src
timeSelector: .//span[@class='meta']/text()
```

#### 场景三：复杂的属性提取

```
itemSelector: //div[contains(@class, 'article')]
titleSelector: .//h1|.//h2         ← 取 h1 或 h2
linkSelector: .//a/@onclick         ← 提取 onclick 里的链接
imageSelector: .//img/@data-lazy    ← 提取 data-lazy
timeSelector: .//time/@datetime     ← 提取 datetime 属性
```

> `|` 是 XPath 的或操作符，取第一个匹配的值。

---

## 5. JSON 路径

适用于 API 接口返回的 JSON 数据。

### 5.1 基本语法

使用点号（`.`）分隔的路径导航到目标字段：

```
data.list           ← root["data"]["list"]
result.articles     ← root["result"]["articles"]
title               ← 直接字段名
title_info.text     ← 嵌套对象
```

### 5.2 列表项选择器

用来定位 JSON 数组，即每条新闻所在的数组：

```json
{
  "data": {
    "list": [
      { "title": "新闻1", "url": "/a/1" },
      { "title": "新闻2", "url": "/a/2" }
    ]
  }
}
```

```
itemSelector: data.list
```

如果数组直接在最外层：

```json
[
  { "title": "新闻1" },
  { "title": "新闻2" }
]
```

```
itemSelector:     ← 留空！直接在根数组上遍历
```

### 5.3 下标索引 [N]

当路径中间有数组时，用 `[N]` 取特定位置的元素（从 0 开始）：

```json
{
  "data": {
    "modules": [
      {
        "radios": [
          { "title": "新闻A", "url": "/a" },
          { "title": "新闻B", "url": "/b" }
        ]
      },
      {
        "radios": [
          { "title": "新闻C", "url": "/c" }
        ]
      }
    ]
  }
}
```

```
itemSelector: data.modules[0].radios    ← 只取第一个 module 下的 radios
```

不加下标时默认展开合并所有 module 的 radios：

```
itemSelector: data.modules.radios       ← 所有 module 的 radios 合并
```

### 5.4 标题/链接/图片/时间/摘要

在每个列表项对象内，用点号路径提取字段值：

```json
{
  "title_info": { "text": "新闻标题" },
  "url": "/article/123",
  "cover": "https://example.com/img.jpg",
  "publish_time": "2024-01-01",
  "summary": "这是摘要",
  "tags": ["科技", "创新"]
}
```

```
titleSelector: title_info.text    ← 嵌套路径
linkSelector: url                 ← 直接字段
imageSelector: cover
timeSelector: publish_time
summarySelector: summary

// tags 是数组，自动逗号连接成 "科技,创新"
tagsSelector: tags
```

### 5.5 数组中取特定字段

如果字段值在嵌套数组里：

```json
{
  "authors": [
    { "name": "张三", "info": { "bio": "记者" } },
    { "name": "李四", "info": { "bio": "编辑" } }
  ]
}
```

```
titleSelector: authors[0].name           ← "张三"
summarySelector: authors[0].info.bio     ← "记者"
```

### 5.6 数组字段自动展开

如果路径最终结果是纯量数组（如 `["a","b","c"]`），自动用逗号连接为字符串：

```
tags → "科技,创新"
```

### 5.7 URL 自动拼接

链接字段如果是相对路径（如 `/article/123`），会自动拼接目标 URL 的域名部分变成 `https://example.com/article/123`。

### 5.8 常见场景示例

#### 场景一：标准 API 分页

```json
{
  "code": 200,
  "data": {
    "page": 1,
    "items": [
      {
        "id": 1,
        "title": "新闻标题",
        "link": "/news/1",
        "image": "https://img.com/1.jpg",
        "created_at": "2024-01-01 10:00",
        "brief": "摘要内容"
      }
    ]
  }
}
```

```
itemSelector: data.items
titleSelector: title
linkSelector: link
imageSelector: image
timeSelector: created_at
summarySelector: brief
```

#### 场景二：嵌套对象字段

```json
{
  "result": {
    "articles": [
      {
        "title_info": { "text": "标题", "color": "red" },
        "source": { "url": "/news/1", "domain": "example.com" },
        "thumb": { "url": "https://img.com/1.jpg", "width": 300 }
      }
    ]
  }
}
```

```
itemSelector: result.articles
titleSelector: title_info.text
linkSelector: source.url
imageSelector: thumb.url
```

#### 场景三：多级模块选择（取第一个）

```json
{
  "data": {
    "blocks": [
      {
        "type": "headline",
        "content": [
          { "title": "头条", "url": "/top" }
        ]
      },
      {
        "type": "list",
        "content": [
          { "title": "新闻1", "url": "/1" },
          { "title": "新闻2", "url": "/2" }
        ]
      }
    ]
  }
}
```

```
itemSelector: data.blocks[1].content    ← 取第2个 block 的 content
titleSelector: title
linkSelector: url
```

---

## 6. 调试功能

编写规则时，点击 **🔧 调试选择器** 按钮可以立即测试：

1. 填写所有选择器字段
2. 点击"调试选择器"
3. 等待抓取完成
4. 弹出结果对话框，显示匹配到的每条新闻的标题、链接、图片、时间、摘要

> 调试和实际运行使用完全相同的解析逻辑，调试通过即代表规则可以正常工作。

### 调试结果说明

- **匹配到 N 条** — 成功提取到 N 条新闻
- **未匹配到任何内容** — 选择器可能写错了，检查选择器语法
- **调试失败: 错误信息** — 网络或解析出错

对话框还提供：
- **复制结果** — 把结果复制到剪贴板
- **原始响应** — 查看服务器返回的原始内容（JSON 模式下是完整 JSON，HTML 模式下是整个 HTML）

---

## 7. 常见问题排查

### 7.1 调试结果显示"未匹配到任何内容"

**CSS 选择器：**
1. 先点"原始响应"查看返回的 HTML 是否包含数据
2. 检查 class 名是否正确（很多网站用动态 class，如 `item_8a3k9`）
3. 尝试用浏览器 F12 检查元素，右键 Copy → Copy selector
4. 如果页面是 JavaScript 渲染的，CSS 选择器无法直接抓取（需找 API 接口改为 JSON 模式）

**XPath 选择器：**
1. 同样先看原始响应确认 HTML 结构
2. 检查路径表达式是否正确，注意 `//` 和 `.//` 的区别
3. 可使用在线 XPath 测试工具先验证

**JSON 路径：**
1. 点"原始响应"确认返回的是 JSON 格式
2. JSON 路径是从根节点开始的，确认路径正确
3. 如果数组是根级别直接留空 itemSelector

### 7.2 标题能匹配到但链接为空

1. CSS 模式：检查选择器是否选对了包含链接的元素，尝试 `a@@data-url` 取自定义属性
2. XPath 模式：检查 `@href` 是否正确，或试试 `@data-url`
3. JSON 模式：检查字段名是否正确

### 7.3 图片抓不到

1. CSS 模式默认会尝试 `src` → `data-src` → `data-original` 等多个懒加载属性，还是不行的可以手动指定：`img@@data-lazy-src`
2. XPath 模式：尝试 `.//img/@data-src`
3. JSON 模式：检查字段路径

### 7.4 网站需要登录或返回错误

1. 在"自定义请求头"中设置 Cookie
2. 检查是否需要设置 Referer
3. 有些网站需要特定的 User-Agent（规则会自动设置默认 UA）

### 7.5 抓取速度慢

- 默认超时是 15 秒，如果网络慢可能导致超时
- 如果目标网站响应慢，暂时没有可调节超时的设置

### 7.6 如何找到 JSON API

网站的数据通常通过以下方式获取：
1. 打开浏览器 F12 → Network 标签
2. 刷新页面，寻找 XHR/Fetch 请求
3. 找到返回 JSON 数据的请求 URL
4. 将规则改为 JSON 路径模式，填入该 URL
5. 分析返回的 JSON 结构，提取字段路径

---

> 本文档对应 Mymeiri 爬虫规则系统的全部功能。
