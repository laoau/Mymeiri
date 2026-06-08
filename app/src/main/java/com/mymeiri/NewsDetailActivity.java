package com.mymeiri;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.mymeiri.rule.executor.CrawlExecutor;
import com.mymeiri.util.AppLogger;
import com.mymeiri.util.ArticleCleaner;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * 新闻详情页 — 阅读模式
 *
 * 使用 ArticleCleaner 用 Jsoup 提取纯净正文（标题 + 时间 + 正文 + 图片），
 * 在 WebView 中展示，禁用 JavaScript，从根本上杜绝广告。
 *
 * Intent 参数:
 *   detail_url  — 新闻链接
 *   news_title  — 新闻标题（备用，优先用解析出的标题）
 */
public class NewsDetailActivity extends AppCompatActivity {

    private WebView webView;
    private ProgressBar progressBar;
    private View layoutError;
    private TextView tvErrorMsg;
    private TextView btnOpenExternal;
    private TextView btnRetry;
    private MaterialToolbar toolbar;
    private String currentUrl;

    // TTS
    private TextToSpeech textToSpeech;
    private boolean ttsReady;
    private String currentCleanText; // 当前提取的纯净文本，供 TTS 朗读

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_news_detail);

        // 详情页使用浅色状态栏，与白色 Toolbar 统一
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(getColor(R.color.surface));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        }

        webView = findViewById(R.id.webView);
        progressBar = findViewById(R.id.progressBar);
        layoutError = findViewById(R.id.layout_error);
        tvErrorMsg = findViewById(R.id.tv_error_msg);
        btnOpenExternal = findViewById(R.id.btn_open_external);
        btnRetry = findViewById(R.id.btn_retry);
        toolbar = findViewById(R.id.toolbar);

        toolbar.setNavigationOnClickListener(v -> onBackPressed());

        // 获取 Intent 传入的新闻 URL
        currentUrl = getIntent().getStringExtra("detail_url");
        String intentTitle = getIntent().getStringExtra("news_title");
        if (intentTitle != null) {
            toolbar.setTitle(intentTitle);
        }

        setupWebView();
        initTts();

        if (currentUrl != null && !currentUrl.isEmpty()) {
            startReaderMode(currentUrl);
        } else {
            showError("暂无详情内容");
        }

        // 用浏览器打开
        btnOpenExternal.setOnClickListener(v -> {
            if (currentUrl != null && !currentUrl.isEmpty()) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)));
            }
        });

        // 重试
        btnRetry.setOnClickListener(v -> startReaderMode(currentUrl));
    }

    // ==================== TTS 朗读 ====================

    private void initTts() {
        textToSpeech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = textToSpeech.setLanguage(Locale.CHINESE);
                ttsReady = (result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_news_detail, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_toggle_mode) {
            if (currentUrl != null && !currentUrl.isEmpty()) {
                startReaderMode(currentUrl);
            }
            return true;
        } else if (id == R.id.action_tts) {
            toggleTts();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void toggleTts() {
        if (textToSpeech == null) return;

        if (textToSpeech.isSpeaking()) {
            textToSpeech.stop();
            Toast.makeText(this, "已停止朗读", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!ttsReady) {
            Toast.makeText(this, "朗读功能暂不可用（语言包缺失）", Toast.LENGTH_SHORT).show();
            return;
        }

        // 使用之前提取的纯净文本朗读
        if (currentCleanText != null && !currentCleanText.trim().isEmpty()) {
            speakText(currentCleanText);
        } else {
            Toast.makeText(this, "暂无内容可朗读", Toast.LENGTH_SHORT).show();
        }
    }

    private void speakText(String text) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, null);
        } else {
            textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null);
        }
        Toast.makeText(this, "正在朗读…", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }
        super.onDestroy();
    }

    // ==================== 阅读模式 ====================

    /** 阅读模式：Jsoup 抓取 → 提取正文 → WebView 展示纯净 HTML */
    private void startReaderMode(String url) {
        showLoading();

        String detailSelectors = getIntent().getStringExtra("detail_selectors");

        if (detailSelectors != null && !detailSelectors.isEmpty()) {
            // 有配置的详情页选择器 → 使用 CrawlExecutor.extractDetail()
            useConfiguredSelectors(url, detailSelectors);
        } else {
            // 无配置 → 使用 ArticleCleaner 自动检测（兜底）
            useAutoDetect(url);
        }
    }

    /** 使用配置的选择器提取详情页内容 */
    private void useConfiguredSelectors(String url, String selectorsJson) {
        try {
            JSONObject sel = new JSONObject(selectorsJson);
            String contentSel = sel.optString("content", "");
            if (contentSel.isEmpty()) {
                useAutoDetect(url);
                return;
            }
            String titleSel = sel.optString("title", null);
            String timeSel = sel.optString("time", null);
            String imageSel = sel.optString("image", null);
            // 优先使用详情页独立选择器类型，否则复用列表页选择器类型
            String selectorType = sel.optString("detailSelectorType", "");
            if (selectorType.isEmpty()) {
                selectorType = sel.optString("selectorType", "css");
            }

            // 详情页字符串截取配置
            boolean extractEnabled = sel.optBoolean("extractEnabled", false);
            String extractStart = sel.optString("extractStart", null);
            String extractEnd = sel.optString("extractEnd", null);

            // 详情页过滤选择器
            String filterSelectors = sel.optString("filterSelectors", null);

            CrawlExecutor.extractDetail(url, selectorType, contentSel, titleSel, timeSel, imageSel,
                    extractEnabled, extractStart, extractEnd, filterSelectors,
                    new CrawlExecutor.CallbackDetail() {
                        @Override
                        public void onSuccess(String cleanHtml) {
                            runOnUiThread(() -> {
                                showContent();
                                String title = extractTitleFromHtml(cleanHtml);
                                if (!title.isEmpty()) toolbar.setTitle(title);
                                currentCleanText = stripHtmlForTts(cleanHtml);
                                webView.loadDataWithBaseURL(url, cleanHtml,
                                        "text/html", "UTF-8", null);
                            });
                        }

                        @Override
                        public void onError(String error) {
                            runOnUiThread(() -> showError(error));
                        }
                    });
        } catch (JSONException e) {
            AppLogger.e("NewsDetail", "详情页选择器 JSON 解析失败", e);
            // JSON 解析失败，降级自动检测
            useAutoDetect(url);
        }
    }

    /** 使用 ArticleCleaner 自动检测（兜底方案） */
    private void useAutoDetect(String url) {
        ArticleCleaner.fetchAndClean(url, new ArticleCleaner.Callback() {
            @Override
            public void onSuccess(String cleanHtml) {
                runOnUiThread(() -> {
                    showContent();

                    // 更新标题（从解析结果中提取）
                    String title = extractTitleFromHtml(cleanHtml);
                    if (!title.isEmpty()) {
                        toolbar.setTitle(title);
                    }

                    currentCleanText = stripHtmlForTts(cleanHtml);

                    // 加载纯净 HTML（禁用 JS，不会加载任何广告）
                    webView.loadDataWithBaseURL(url, cleanHtml,
                            "text/html", "UTF-8", null);
                });
            }

            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> showError(errorMessage));
            }
        });
    }

    /** WebView 配置：禁用 JS，阻止外部链接跳转 */
    private void setupWebView() {
        webView.getSettings().setJavaScriptEnabled(false);
        webView.getSettings().setLoadWithOverviewMode(true);
        webView.getSettings().setUseWideViewPort(true);
        webView.getSettings().setBuiltInZoomControls(true);
        webView.getSettings().setDisplayZoomControls(false);
        webView.getSettings().setDomStorageEnabled(false);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setBlockNetworkImage(false);

        // 点击链接用系统浏览器打开
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                return true;
            }
        });
    }

    // ==================== 工具方法 ====================

    /** 从 ArticleCleaner 生成的 HTML 中提取纯文本，用于 TTS 朗读 */
    private String stripHtmlForTts(String html) {
        if (html == null) return "";
        return android.text.Html.fromHtml(html)
                .toString().trim();
    }

    /** 从 ArticleCleaner 生成的 HTML 中提取标题 */
    private String extractTitleFromHtml(String html) {
        int start = html.indexOf("<h1 class='article-title'>");
        if (start < 0) return "";
        start += "<h1 class='article-title'>".length();
        int end = html.indexOf("</h1>", start);
        if (end < 0) return "";
        return android.text.Html.fromHtml(html.substring(start, end))
                .toString().trim();
    }

    private void showLoading() {
        progressBar.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(true);
        webView.setVisibility(View.GONE);
        layoutError.setVisibility(View.GONE);
    }

    private void showContent() {
        progressBar.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        layoutError.setVisibility(View.GONE);
    }

    private void showError(String message) {
        webView.setVisibility(View.GONE);
        progressBar.setVisibility(View.GONE);
        layoutError.setVisibility(View.VISIBLE);
        tvErrorMsg.setText(message != null ? message : "加载失败");
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
    }
}
