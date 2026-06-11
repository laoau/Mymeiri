# Mymeiri 爬虫规则完整指南

## 目录

1. [概述](#1-概述)
2. [通用配置](#2-通用配置)
3. [CSS 选择器完整语法](#3-css-选择器完整语法)
4. [XPath 选择器](#4-xpath-选择器)
5. [JSON 路径](#5-json-路径)
6. [字符串截取](#6-字符串截取)
7. [列表页规则](#7-列表页规则)
8. [详情页规则](#8-详情页规则)
9. [视频提取](#9-视频提取)
10. [决策树](#10-决策树)
11. [调试功能](#11-调试功能)
12. [常见问题排查](#12-常见问题排查)

---

## 1. 概述

每条爬虫规则定义如何从一个网页或 API 中提取数据。规则分为两层：

- **列表页规则** — 从列表页提取每条新闻的标题、链接、图片等
- **详情页规则** — 点击列表项后，从详情页提取正文、视频等

支持三种选择器类型，可在列表页和详情页分别设置：

| 类型 | 适用场景 |
|------|---------|
| **CSS 选择器** | 标准 HTML 网页（最常用） |
| **XPath** | 结构复杂的 HTML |
| **JSON 路径** | API 接口或内嵌 JSON 数据 |

---

## 2. 通用配置

### 2.1 基础字段

| 字段 | 必填 | 说明 |
|------|------|------|
| 规则名称 | 是 | 在列表中显示的名称 |
| 目标网址 | 是 | 要抓取的网页或 API URL |
| 目标 Tab | 否 | 数据归入首页的哪个标签页 |
| 自定义请求头 | 否 | JSON 格式，如 `{"Cookie":"..."}` |

### 2.2 选择器类型切换

列表页和详情页可以独立设置选择器类型：

- **列表页选择器类型** — 影响标题、链接、图片等列表字段
- **详情页选择器类型** — 影响正文、视频等详情字段

### 2.3 选择器通用语法

所有选择器字段遵循统一的 `selector@@mode` 语法：

```
selector              → 选择元素（CSS/XPath/JSON路径）
@@mode                → 指定取值方式（可选，不写则用默认）
@@between(p,s)        → 在取到的文本中进一步截取（可选）
```

**完整形式：** `selector@@mode@@between(prefix,suffix)`

---

## 3. CSS 选择器完整语法

### 3.1 基本选择器

| 写法 | 含义 | 示例 |
|------|------|------|
| `.class` | class 选择器 | `.news-item` |
| `#id` | ID 选择器 | `#main` |
| `tag` | 标签选择器 | `div`, `a`, `img`, `script` |
| `parent > child` | 直接子元素 | `ul > li` |
| `parent child` | 后代元素 | `.list .item` |
| `tag[attr]` | 属性选择器 | `a[href]` |
| `tag[attr=val]` | 属性值匹配 | `div[class=item]` |
| `sel1, sel2` | 组合选择器 | `h2.title, h3.entry-title` |
| `tag:nth-of-type(N)` | 第 N 个标签 | `script:nth-of-type(3)` |

### 3.2 `@@` 模式语法

| 写法 | 含义 | 适用场景 |
|------|------|---------|
| **不写 `@@`** | 按字段类型自动回退（见下方） | 标题、链接、图片等 |
| `@@attr` | 取指定属性 | `@@href`、`@@data-src` |
| `@@text()` | 取元素纯文本 | 脚本内容、隐藏文本 |
| `@@html` | 取 innerHTML | 富文本内容 |
| `@@between(p,s)` | 在结果中截取 p→s 之间的内容 | 从脚本文本中提取 URL |

#### 默认自动回退行为

不写 `@@` 时的按字段默认行为：

| 选择器用途 | 默认尝试顺序 |
|-----------|------------|
| 标题/时间/摘要 | `text()` |
| 链接 | `abs:href` → `href` |
| 图片 | `abs:src` → `src` → `data-src` → `data-original` → `data-lazy-src` → `data-original-src` → `data-actualsrc` |
| 视频（详情页） | `src` → `href` → `data-src` → `data-url` → `data-video` → `text()` |

### 3.3 `@@between()` 子串截取

从取到的文本中提取指定标记之间的内容：

```
selector@@mode@@between(prefix,suffix)
```

| 参数 | 说明 |
|------|------|
| `prefix` | 开始标记，从此之后开始取 |
| `suffix` | 结束标记，遇到第一个此字符停止 |
| `\,` | 如果 prefix 或 suffix 中包含逗号，用 `\,` 转义 |

**示例：**

```
// 从 script 文本中提取 mobileUrl 的值
script@@text()@@between(mobileUrl":",")

// 从文本中提取标题
.title@@between(【,】)

// prefix 中含逗号时需要转义
.data@@between(key1\\:value1\\,,end)
```

#### 补充说明

- `@@between` 支持在所有选择器字段中使用，不限视频
- prefix 和 suffix 在原始文本中必须存在，否则返回空
- 只取第一个匹配项

### 3.4 URL 自动拼接

提取到的相对路径自动拼接为绝对 URL（基于页面 URL）。

### 3.5 完整示例

```css
/* 列表页：标准新闻列表 */
itemSelector: .news-list > .item
titleSelector: h2.title
linkSelector: a
imageSelector: img
timeSelector: .time
summarySelector: p.desc

/* 详情页：正文用CSS，视频从脚本截取 */
contentSelector: .article-body
videoSelector: script@@text()@@between(videoUrl":",")

/* 提取脚本中的 JSON 数据 */
titleSelector: script@@text()@@between(title":",")

/* 取自定义属性 */
imageSelector: img@@data-original
linkSelector: a@@data-url
```

---

## 4. XPath 选择器

### 4.1 基本语法

| 写法 | 含义 |
|------|------|
| `//tag` | 文档中所有 tag |
| `//tag[@class='val']` | class 匹配 |
| `.//tag` | 相对路径（在当前列表项内查找） |
| `tag1/tag2` | 路径层级 |
| `@attr` | 取属性值 |

### 4.2 取值方式

- **标题/时间/摘要**：直接取文本，如 `.//h2`
- **链接/图片**：用 `@attr` 取属性，如 `.//a/@href`、`.//img/@data-src`

### 4.3 建议

所有子选择器都使用 `.//` 相对路径，避免匹配到外部元素。

---

## 5. JSON 路径

### 5.1 基本语法

| 写法 | 含义 |
|------|------|
| `field` | 直接字段 |
| `a.b.c` | 嵌套路径 |
| `array[0]` | 数组下标（从 0 开始） |
| `array` | 遍历数组合并 |

### 5.2 列表页

```json
{ "data": { "list": [ { "title": "...", "url": "..." } ] } }
```

```
itemSelector: data.list
titleSelector: title
linkSelector: url
```

### 5.3 详情页（配合字符串截取）

当页面内嵌 JSON 数据时（如 `window.__INITIAL_STATE__`）：

```
选择器类型: JSON
☑ 字符串截取
开始标记: window.__INITIAL_STATE__=
结束标记: ;(function
正文选择器: article.content
视频选择器: videoInfo.playUrl
```

---

## 6. 字符串截取

### 6.1 整体截取（勾选"字符串截取"）

从整个页面源码中截取开始标记和结束标记之间的内容，作为 JSON 解析。

适用于页面内嵌 JSON 数据的场景：

```
☑ 字符串截取
开始标记: var allData =
结束标记: ;var
选择器类型: JSON
正文选择器: fiction[0].contentData.contentList[0].data
视频选择器: fiction[0].contentData.contentList[1].data.mobileUrl
```

### 6.2 局部截取（`@@between`）

在单个选择器内对提取结果进行子串截取，不改变整体配置：

```
// 不需要勾选"字符串截取"，也不需要切换 JSON 模式
// 正文还是 CSS 选择器，视频用 @@between 从脚本里截

选择器类型: CSS
正文选择器: .article-body
视频选择器: script@@text()@@between(mobileUrl":",")
```

**与整体截取的区别：**

| 方式 | 作用范围 | 配置方式 |
|------|---------|---------|
| 整体截取 | 整个页面 → JSON → 所有字段 | 勾选复选框 + 设置标记 |
| `@@between` | 单个选择器取到的文本 | 在字段字符串里写 |

---

## 7. 列表页规则

### 7.1 必须字段

| 字段 | 说明 |
|------|------|
| 列表项选择器 | 选取每条新闻的外层容器元素 |
| 标题选择器 | 在列表项内提取标题文本 |
| 链接选择器 | 在列表项内提取详情页链接 |

### 7.2 可选字段

| 字段 | 说明 |
|------|------|
| 图片选择器 | 提取封面图 |
| 时间选择器 | 提取发布时间 |
| 摘要选择器 | 提取内容摘要 |

### 7.3 多字段拼接 `||`

支持用 `||` 拼接多个选择器的结果：

```
// 两个选择器的文本用空格拼接
.title||.subtitle

// 中间加自定义分隔符
.time|| - ||.date

// 第一个取 html，第二个取 text
.title@@html||.subtitle
```

### 7.4 分页

支持自动遍历分页：

```
☑ 启用分页
分页参数名: page
最大页数: 20
```

URL 中使用 `{page}` 占位符，或自动拼接 `?page=N`。

---

## 8. 详情页规则

### 8.1 字段说明

详情页规则在爬虫规则编辑弹窗底部配置：

| 字段 | 说明 | 默认行为 |
|------|------|---------|
| 正文选择器 | 提取文章正文 HTML | 自动检测（ArticleCleaner） |
| 标题选择器 | 提取文章标题 | 自动从 HTML 元数据取 |
| 时间选择器 | 提取发布时间 | — |
| 图片选择器 | 提取封面图 | — |
| **视频选择器** | **提取视频播放地址** | — |
| 选择器类型 | 详情页专用类型 | 默认同列表页 |

### 8.2 正文提取

正文选择器支持 CSS/XPath/JSON 三种模式，取到的内容自动过滤无关元素（导航、广告等），生成干净的阅读 HTML。

**不配正文选择器时**，系统会用 ArticleCleaner 自动检测正文。

### 8.3 视频提取

视频选择器从详情页中提取视频播放地址。

**CSS 模式下的自动回退：**
```
src → href → data-src → data-url → data-video → text()
```

**常见写法：**

| 写法 | 场景 |
|------|------|
| `video` | 标准 `<video>` 标签 |
| `video@@src` | 明确取 src 属性 |
| `iframe@@src` | 嵌入式播放器 |
| `script@@text()@@between(url":",")` | 从脚本文本中截取 URL |

### 8.4 正文与视频独立配置

正文和视频共用选择器类型和字符串截取设置，但可以靠 `@@between` 实现各自独立：

```
// 正文用 CSS 取页面元素
// 视频从脚本文本中截取
// 两者互不影响

选择器类型: CSS            ← 正文用
正文选择器: .article-body  ← CSS 选择器
视频选择器: script@@text()@@between(mobileUrl":","")
                          ← 不依赖选择器类型，直接从文本截取
```

---

## 9. 视频提取

### 9.1 提取流程

```
用户点击列表项
    │
    ├─ 有 video 选择器？
    │   ├─ 提取视频地址（CSS/XPath/JSON）
    │   │   ├─ 成功 → AudioPlayerActivity 播放
    │   │   └─ 失败 → VideoSniffer 嗅探（WebView）
    │   │       ├─ 嗅到 → 播放
    │   │       └─ 失败 → 阅读模式
    │   └─ 无 video → 继续
    │
    ├─ B站视频/直播 → API 获取地址 → 播放
    │
    ├─ .mp4/.m3u8 等 → 直接播放
    │
    └─ 其他 → 阅读模式
```

### 9.2 VideoSniffer 嗅探机制

当选择器提取失败时，VideoSniffer 使用隐藏 WebView 加载页面，通过三层手段寻找视频：

1. **扫 DOM** — 找 `<video>`、`<audio>`、`<iframe>` 标签
2. **扫 JS 变量** — 搜索 `__NUXT__`、`__INITIAL_STATE__`、`allData` 等常见变量
3. **扫 script 标签** — 在脚本文本中正则匹配 `.mp4`、`.m3u8` 链接

### 9.3 视频地址来源

视频 URL 通常藏在以下位置（按推荐顺序）：

| 来源 | 提取方式 | 示例 |
|------|---------|------|
| API 接口 | JSON 路径 | API 返回 `{ "videoUrl": "..." }` |
| 内嵌 JSON | 截取 + JSON 路径 | `<script>var allData={"videoUrl":"..."}</script>` |
| 页面元素 | CSS 属性 | `<video src="...">`、`<div data-url="...">` |
| 脚本文本 | `@@text()@@between()` | `<script>...url:"..."...</script>` |

---

## 10. 决策树

```
用户点击列表项
    │
    ├─ URL 是 .mp4/.m3u8 等直接媒体？
    │   └─ AudioPlayerActivity（纯播放）
    │
    ├─ 有 video 选择器？
    │   ├─ 选择器提取视频
    │   │   ├─ 成功 → AudioPlayerActivity
    │   │   └─ 失败 → VideoSniffer 嗅探
    │   │       ├─ 嗅到 → AudioPlayerActivity
    │   │       └─ 嗅不到 → 阅读模式
    │   └─ 降级阅读模式
    │
    ├─ B站视频/直播
    │   └─ API → AudioPlayerActivity
    │
    ├─ 流媒体扩展名
    │   └─ AudioPlayerActivity
    │
    ├─ HEAD 检测到音视频 Content-Type
    │   └─ AudioPlayerActivity
    │
    └─ 默认 → NewsDetailActivity
        ├─ 有正文选择器 → 按规则提取
        └─ 无 → ArticleCleaner 自动检测
```

---

## 11. 调试功能

点击 **🔧 调试选择器** 按钮可以立即测试：

1. 填写所有选择器字段
2. 点击调试
3. 查看匹配结果

结果对话框提供：

- **匹配到 N 条** — 成功
- **未匹配到任何内容** — 选择器可能写错
- **原始响应** — 查看服务器返回的原始内容（用于分析 JSON 结构或 HTML 结构）

---

## 12. 常见问题排查

### 12.1 列表中标题能匹配但链接为空

- CSS 模式：尝试 `a@@data-url` 取自定义属性
- XPath 模式：检查 `@href` 或 `@data-url`
- JSON 模式：检查字段名

### 12.2 图片抓不到

- 默认自动回退 `src` → `data-src` → `data-original` 等
- 手动指定：`img@@data-lazy-src`

### 12.3 视频选择器提取不到

- 页面的 `<video>` 可能是 JS 动态生成的，原始 HTML 里没有
- 尝试从脚本中截取：`script@@text()@@between(videoUrl":",")`
- 或用 JSON 模式截取页面内嵌的 `allData`
- 最后 VideoSniffer 会用 WebView 自动嗅探

### 12.4 `@@between` 截取不到

- 检查 prefix 和 suffix 在文本中是否确实存在
- 注意大小写和特殊字符
- 如果 prefix 或 suffix 包含逗号，用 `\,` 转义

### 12.5 正文和视频都用 CSS 但正文有图片、视频想从脚本取

这是支持的：

```
选择器类型: CSS
正文选择器: .article-body          ← CSS 正常取
视频选择器: script@@text()@@between(mobileUrl":",")
                                   ← 也是 CSS，只是取 script 的文本再截
```

两者不冲突。视频选择器用 `@@text()@@between()` 直接从文本中截取 URL，不依赖选择器类型切换。

### 12.6 如何找到视频地址

1. 打开浏览器 F12 → Network 标签 → 筛选 Media/XHR
2. 刷新页面或点击播放按钮
3. 找 `.mp4`、`.m3u8` 请求或返回 JSON 的 API
4. 分析数据来源，选择对应提取方式
