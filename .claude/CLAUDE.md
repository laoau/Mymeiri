# Mymeiri 项目指令

## 项目概况
- **类型**: Android 新闻爬虫 App（Java）
- **编译**: 用户自行用 AndroidIDE 编译，我不执行任何 gradlew/build 命令
- **语言**: 所有回答、注释、提交信息使用中文
- **API 级别**: 需兼容低版本 Android

---

## 代码规范

### 异常处理
- 禁止 `catch (Exception ignored) {}` 静默吞异常
- 必须至少: `Log.e(TAG, "描述", e)` + 用户可见的 Toast/Snackbar
- 网络请求失败必须有兜底 UI（错误提示、重试按钮）

### 日志
- 使用 `android.util.Log`（`Log.d`/`Log.e`/`Log.i`）
- 每个类声明 `private static final String TAG = "类名";`
- 关键分支必须加日志（网络请求、数据解析、用户操作）

### 线程
- 禁止 `new Thread(...)` 裸创建
- 优先使用 `HandlerThread` / `Executors` 线程池
- UI 线程更新用 `Handler(Looper.getMainLooper())` 或 `runOnUiThread()`

### Handler（Android 特有）
- **必须使用静态内部类 + WeakReference** 防止内存泄漏
- 示例:
  ```java
  private static class SafeHandler extends Handler {
      private final WeakReference<Activity> ref;
      SafeHandler(Activity activity) { ref = new WeakReference<>(activity); }
      @Override public void handleMessage(Message msg) {
          Activity a = ref.get();
          if (a == null || a.isFinishing()) return;
          // ...
      }
  }
  ```

### Context
- 全局单例使用 `getApplicationContext()`
- 不将 Activity Context 赋值给 static 变量
- 生命周期敏感操作（如注册广播）必须在 `onDestroy` 反注册

### 资源
- 字符串放 `strings.xml`，不硬编码中文
- 颜色值放 `colors.xml`
- 尺寸放 `dimens.xml`

### 网络
- 所有网络请求通过 `NetworkClient`（OkHttp 单例）
- 添加 User-Agent 请求头
- B站等站点需设置 Referer

---

## 项目架构

- MVVM 模式：Fragment + ViewModel + Repository
- 详情页跳转：`ContentTypeUtil.openUrl()` 统一入口
- 爬虫引擎：`CrawlExecutor`（支持 CSS/XPath/JSON 三种选择器）
- CSS 选择器语法：
  - `a@@href` → 提取 href 属性
  - `a@@html` → 提取 innerHTML
  - `a@@sylt@@between(前缀,后缀)` → 先提取属性值，再从中截取前缀和后缀之间的内容。**CSS/XPath/JSON 三种模式的所有字段选择器均支持** `@@between()` 语法。如果参数值中包含逗号，用 `\,` 转义。
  - 多字段拼接：`a@@href||{timestamp}` 或 `.title||-||.subtitle`（`||` 奇数段偶数段交替模式）
- 从页面提取到的链接（linkSelector/imageSelector）同样支持 `{timestamp}` 等占位符，经过 `resolveUrl()` 时自动替换
- 规则存储：SharedPreferences（Gson 序列化）

### 占位符语法
`CrawlExecutor.preprocessString()` 统一处理所有字符串占位符，URL、请求头值均支持：

| 占位符 | 含义 |
|--------|------|
| `{timestamp}` | 当前 Unix 时间戳（秒） |
| `{random}` | 随机 6 位数字 |
| `{page}` | 分页页码（仅分页模式下有效，替换 URL 中 `{page}` 而非追加参数） |
| `{ua}` | 从 UA 池随机选取一个 User-Agent（仅在请求头值中使用） |
| `{yyyy}` | 当前年份 4 位 |
| `{MM}` | 当前月份 2 位 (01-12) |
| `{dd}` | 当前日 2 位 (01-31) |
| `{yyyyMMdd}` | 紧凑日期 8 位 |
| `{yyyy-MM-dd}` | 标准日期 |

日期支持偏移：`{yyyyMMdd-1}`=昨天，`{yyyy-MM-dd+7}`=一周后，`{MM-1}`=上月，`{dd+3}`=三天后。

请求头值中可用 `{ua}` 占位符，自动从 UA 池随机选取一个替换：
```
{"User-Agent": "{ua}", "Referer": "https://example.com"}
```

### 规则继承
- 字段 `extendsRuleName` 指定父规则名称
- 子规则中 null/空字段自动从父规则继承（导入导出各自独立）
- 支持链式继承；循环引用自动检测并断开
- 父规则通常 `enabled=false`，不创建 Tab
- EditRuleDialog 中编辑继承规则时，空字段会显示 hint 提示父规则的值

### User-Agent 池
- 字段 `userAgents`：JSON 数组 `["UA1","UA2"]`
- 每次请求随机选取一个；为 null 时使用默认 UA
- 也可在自定义请求头中用 `{ua}` 占位符引用

### 分页遍历
- 字段 `paginationEnabled` + `paginationParamName` + `paginationMaxPages`
- 自动拼接 URL + `?参数名=页码`，空结果页自动停止
- 如果 URL 中包含 `{page}` 占位符，则替换 `{page}` 而非追加查询参数（适用于路径式分页，如 `/page/{page}/`）
- `paginationDedupByTitle`：为 true 时按标题去重（避免跨页重复条目）
- 调试时实际请求的 URL 会显示在结果弹窗顶部

### CrawlRequest Builder API
`CrawlExecutor.execute(CrawlRequest, Callback)` 提供 Builder 模式替代 24 参数长签名：
```java
CrawlRequest req = new CrawlRequest.Builder()
    .url("https://example.com")
    .selectorType("css")
    .itemSelector(".item")
    .titleSelector("h2 a")
    .linkSelector("a")
    .userAgentsJson("[\"UA1\",\"UA2\"]")
    .paginationEnabled(true)
    .paginationParamName("page")
    .paginationMaxPages(10)
    .paginationDedupByTitle(true)
    .build();
CrawlExecutor.execute(req, callback);
```

### 导入规则警告
从 JSON 导入规则时，如果某规则的 `extendsRuleName` 指向的父规则既不在已有规则中也不在导入集合中，会生成警告信息。导入完成后弹窗列出所有未解析的继承引用。

### 包结构
```
com.mymeiri
  ├── rule/          爬虫规则管理
  │   ├── executor/  爬虫执行引擎
  │   └── ...
  ├── ui/
  │   └── fragment1/ 列表页 Fragment + Adapter + ViewModel
  ├── util/          工具类
  └── ...
```

---

## B站视频播放流程（特殊逻辑）

1. 用户点击新闻 → `ContentTypeUtil.openUrl()`
2. 检查 `detailSelectorsJson`：
   - 有 `video` 字段 → `extractAndPlay()` 用选择器提取视频地址
   - 无 `video` 字段 + URL 含 `bilibili.com/video/` → `playBilibiliVideo()`
3. `playBilibiliVideo()`:
   - 提取 BVID（BV 号）或 AID（AV 号）
   - view API 获取 cid + BVID（`?bvid=BVxxx` 或 `?aid=123456`）
   - playurl API 获取 MP4 地址（仅用 `?bvid=BVxxx`）
   - 启动 `AudioPlayerActivity` 播放
4. `NewsDetailActivity` 兜底：WebView 阅读模式加载

---

## 用户偏好
- 我只提供代码修改，不代为编译验证
- 说明修改了哪些文件、改了啥，让用户自己在 AndroidIDE 重建
