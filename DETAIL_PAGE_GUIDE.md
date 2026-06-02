# Mymeiri 详情页规则配置指南

## 目录

1. [概述](#1-概述)
2. [正文提取配置](#2-正文提取配置)
3. [视频提取配置（新增）](#3-视频提取配置新增)
4. [优先级与降级机制](#4-优先级与降级机制)
5. [JSON 路径模式（详情页）](#5-json-路径模式详情页)
6. [选择器写法速查](#6-选择器写法速查)
7. [实战示例](#7-实战示例)

---

## 1. 概述

详情页规则是在爬虫规则编辑弹窗底部 **「详情页配置」** 区配置的。它控制点击新闻列表项后，如何从详情页提取内容。

| 字段 | 说明 | 效果 |
|------|------|------|
| 正文选择器 | 提取文章正文的 HTML（JSON 模式下取字段文本） | 阅读模式展示纯净文章 |
| 标题选择器 | 提取文章标题（可选） | 显示在顶栏 |
| 时间选择器 | 提取发布时间（可选） | — |
| 图片选择器 | 提取封面图（可选） | — |
| **🎬 视频选择器** | **提取视频播放地址** | **直接播放视频** |
| 选择器类型 | 详情页专用的 CSS / XPath / JSON 切换 | 独立于列表页选择器类型 |

---

## 2. 正文提取配置

### 2.1 基本用法

在规则编辑底部填写：

```
正文选择器: .article-content
标题选择器: h1.article-title
时间选择器: .publish-time
图片选择器: .cover img
```

**不写 `@@attr` 时**，提取逻辑会自动回退尝试多个属性：

- **图片**：`src` → `data-src` → `data-original` → `data-lazy-src` → `data-original-src` → `data-actualsrc`
- **标题/时间**：取元素的 `text()` 文本

### 2.2 指定属性

如果只想取某个特定属性，用 `@@attr` 语法：

| 写法 | 效果 |
|------|------|
| `img@@data-src` | **只**取 `data-src`，不尝试其他 |
| `img@@src` | **只**取 `src` |
| `a@@href` | 提取链接 |
| `div@@data-time` | 提取自定义属性 |

### 2.3 XPath 写法

切换选择器类型为 XPath 后：

```
正文选择器: .//div[@class='article-content']
标题选择器: .//h1
图片选择器: .//img/@src
```

---

## 3. 视频提取配置（新增）🎬

### 3.1 配置方法

在规则编辑的 **「视频选择器」** 字段填写提取视频地址的选择器：

```
视频选择器: video@@src
```

### 3.2 自动回退

不写 `@@attr` 时，自动尝试多个属性：

`src` → `href` → `data-src` → `data-url` → `data-video` → `text()`

所以也可以直接写：

```
视频选择器: video
```

它会自动找到第一个非空的 `src` / `data-src` / `data-url` / `data-video`。

### 3.3 常见写法

| 场景 | 选择器 | 说明 |
|------|--------|------|
| `<video src="...">` | `video` 或 `video@@src` | 标准 video 标签 |
| `<video data-src="...">` | `video` 或 `video@@data-src` | 懒加载 video |
| `<iframe src="...">` | `iframe@@src` | 嵌入式播放器 |
| `<div data-video="...">` | `div@@data-video` | 自定义属性 |
| XPath video 标签 | `.//video/@src` | — |
| XPath iframe | `.//iframe/@src` | — |

### 3.4 工作流程

```
列表中点击条目
    ↓
ContentTypeUtil 检测到 video 选择器
    ↓
爬虫抓取详情页，提取视频地址
    ↓
成功 → 打开播放器播放视频
失败 → 自动降级到正文提取（阅读模式）
```

---

## 4. 优先级与降级机制

| 情况 | 行为 |
|------|------|
| **有 video 选择器 + 提取成功** | 🎬 播放视频 |
| **有 video 选择器 + 提取失败** | 📄 降级为正文提取（阅读模式） |
| **无 video 选择器 + 有正文选择器** | 📄 按选择器提取正文 |
| **无 video 选择器 + 无正文选择器** | 🔄 ArticleCleaner 自动检测正文 |
| **URL 直接是 .mp4/.m3u8 等** | 🎬 直接播放，不爬取详情页 |

### 完整决策树

```
用户点击列表项
    │
    ├─ URL 扩展名是 .mp4/.m3u8/…?
    │   └─ ✅ 直接 AudioPlayerActivity
    │
    ├─ detailSelectors 中有 video 字段?
    │   ├─ 提取成功 → ✅ AudioPlayerActivity
    │   └─ 提取失败 → 📄 降级
    │
    ├─ HEAD 请求检测 Content-Type
    │   ├─ 是音视频 → ✅ AudioPlayerActivity
    │   └─ 是网页 → 📄 NewsDetailActivity
    │
    └─ NewsDetailActivity
        ├─ 有 detail_selectors → 按规则提取正文
        └─ 无 detail_selectors → ArticleCleaner 自动检测
```

---

## 5. JSON 路径模式（详情页）

### 5.1 适用场景

详情页选择器类型切换到 **JSON** 后，正文/标题等字段使用 JSON 路径提取。适用于：

- 详情页是 JSON API 接口
- 页面内嵌 JSON 数据（配合字符串截取）
- 后端返回结构化 JSON 数据

### 5.2 基本写法

正文选择器、标题选择器等字段用点号路径导航到目标字段：

```json
{
  "data": {
    "content": "<p>文章内容HTML</p>",
    "title_info": { "text": "文章标题" },
    "publish_time": "2024-01-01"
  }
}
```

```
正文选择器: data.content
标题选择器: data.title_info.text
时间选择器: data.publish_time
```

### 5.3 详情页 JSON 与字符串截取配合

很多网站将数据以 JSON 形式嵌入 HTML 中（如 `window.__INITIAL_STATE__=...`），可以：

1. 勾选 **「字符串截取」**
2. 填写开始标记和结束标记，截取出 JSON 部分
3. 选择器类型切换到 **JSON**
4. 用 JSON 路径提取正文、标题等

```
开始标记: window.__INITIAL_STATE__=
结束标记: ;(function
选择器类型: JSON
正文选择器: videoInfo.title
标题选择器: videoInfo.desc
```

### 5.4 嵌套路径 / 数组

| 写法 | 含义 |
|------|------|
| `data.content` | 嵌套路径 |
| `data.list[0].title` | 取数组第 1 项 |
| `tags` | 纯量数组自动逗号连接 |

---

## 6. 选择器写法速查

### CSS 模式

| 语法 | 含义 |
|------|------|
| `div.article` | class 选择器 |
| `div > p.title` | 子元素选择器 |
| `.content .text` | 后代选择器 |
| `img@@data-src` | 取 `data-src` 属性 |
| `img` | 自动回退尝试 `src`→`data-src`→... |
| `a@@href` | 取 `href` 属性 |
| `.title@@html` | 取 innerHTML |
| `.a\|\|-sep\|\|.b` | 多字段拼接 |

### XPath 模式

| 语法 | 含义 |
|------|------|
| `.//div[@class='content']` | 相对路径 |
| `.//img/@src` | 取 `src` 属性 |
| `.//a/@data-src` | 取 `data-src` 属性 |
| `.//video` | 取 video 标签文本 |
| `.//iframe/@src` | 取 iframe 的 src |

---

## 6. 实战示例

### 示例 1：图文新闻站

```
正文选择器: .article-body
标题选择器: h1.title
时间选择器: .time
图片选择器: .cover img
视频选择器: (空)
```

→ 点击后阅读模式展示纯净文章。

### 示例 2：视频新闻站（如 B站）

```
正文选择器: #read-article-content
标题选择器: h1.video-title
视频选择器: video
```

→ 点击后优先提取视频地址播放，提取失败则降级看文章。

### 示例 3：iframe 嵌入视频

```
视频选择器: iframe@@src
```

→ 提取 iframe 的 `src` 属性作为视频地址播放。

### 示例 4：自定义属性视频

```
视频选择器: .video-box@@data-url
```

→ 从 `div.video-box` 的 `data-url` 属性提取视频地址。
