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
- 规则存储：SharedPreferences（Gson 序列化）
- 图片加载：Glide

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
