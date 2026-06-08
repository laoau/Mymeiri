package com.mymeiri;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.Player;
import androidx.media3.ui.PlayerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.mymeiri.service.MediaPlaybackService;
import com.mymeiri.util.ContentTypeUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 媒体播放页面 - 绑定到 MediaPlaybackService 实现后台播放
 * 按 Home 键后服务在后台继续播放，通知栏可控制暂停/停止
 */
public class AudioPlayerActivity extends AppCompatActivity {

    private static final String TAG = "AudioPlayer";

    private PlayerView playerView;
    private TextView tvAudioPlaceholder;
    private MaterialToolbar toolbar;
    // 分P切换控件
    private LinearLayout layoutEpisodeControls;
    private TextView btnPrevEpisode, btnNextEpisode, tvEpisodeInfo;
    /** 全屏切换 */
    private ImageButton btnFullscreen;
    private boolean isFullscreen;

    /** 分P数据 */
    private String bvid;
    private JSONArray episodesList;
    private int currentEpisodeIndex;
    /** 故障转移：同一频道的多个播放源 */
    private List<String> fallbackUrls;
    private int currentFallbackIndex;
    /** 服务未就绪时缓存的切换请求 */
    private int pendingEpisodeIndex = -1;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    /** 控制栏（toolbar + 分P栏）显隐 */
    private boolean controlsVisible = true;
    private float touchDownX, touchDownY;
    private long touchDownTime;
    private final android.os.Handler autoHideHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable autoHideRunnable = () -> hideControls();

    private MediaPlaybackService playbackService;
    private boolean serviceBound;

    /** 播放状态监听器 */
    private final MediaPlaybackService.OnStateChangeListener stateListener =
            new MediaPlaybackService.OnStateChangeListener() {
        @Override
        public void onStateChanged(int state, boolean isPlaying) {
            updatePlaceholderVisibility();
        }

        @Override
        public void onError(String message) {
            // 尝试故障转移：切换到下一个可用的源
            if (fallbackUrls != null && currentFallbackIndex < fallbackUrls.size() - 1) {
                currentFallbackIndex++;
                final String nextUrl = fallbackUrls.get(currentFallbackIndex);
                final String title = getIntent().getStringExtra("audio_title");
                Log.d(TAG, "播放失败，切换到备用源[" + currentFallbackIndex + "]: " + nextUrl);
                runOnUiThread(() -> {
                    Toast.makeText(AudioPlayerActivity.this,
                            "切换备用源 " + (currentFallbackIndex + 1) + "/" + fallbackUrls.size(),
                            Toast.LENGTH_SHORT).show();
                    if (playbackService != null) {
                        playbackService.play(nextUrl, title, nextUrl);
                    }
                });
            } else {
                runOnUiThread(() ->
                        Toast.makeText(AudioPlayerActivity.this,
                                "播放失败: " + message, Toast.LENGTH_LONG).show());
            }
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            MediaPlaybackService.LocalBinder binder = (MediaPlaybackService.LocalBinder) service;
            playbackService = binder.getService();
            serviceBound = true;

            // 将服务中的 ExoPlayer 绑定到 PlayerView
            if (playerView != null) {
                playerView.setPlayer(playbackService.getPlayer());
            }

            // 监听播放状态，更新占位图
            playbackService.addStateListener(stateListener);
            updatePlaceholderVisibility();

            // 执行待处理的分P切换
            if (pendingEpisodeIndex >= 0) {
                int idx = pendingEpisodeIndex;
                pendingEpisodeIndex = -1;
                doSwitchEpisode(idx);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            playbackService = null;
            serviceBound = false;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio_player);

        // 播放视频时防止系统休眠熄屏
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        playerView = findViewById(R.id.player_view);
        tvAudioPlaceholder = findViewById(R.id.tv_audio_placeholder);
        toolbar = findViewById(R.id.toolbar);
        layoutEpisodeControls = findViewById(R.id.layout_episode_controls);
        btnPrevEpisode = findViewById(R.id.btn_prev_episode);
        btnNextEpisode = findViewById(R.id.btn_next_episode);
        tvEpisodeInfo = findViewById(R.id.tv_episode_info);

        btnFullscreen = findViewById(R.id.btn_fullscreen);
        btnFullscreen.setOnClickListener(v -> toggleFullscreen());

        toolbar.setNavigationOnClickListener(v -> {
            if (isFullscreen) {
                toggleFullscreen();
            } else {
                finish();
            }
        });

        Intent intent = getIntent();
        String url = intent.getStringExtra("audio_url");
        String title = intent.getStringExtra("audio_title");
        String refererUrl = intent.getStringExtra("referer_url");
        String coverImageUrl = intent.getStringExtra("cover_image_url");

        // 读取故障转移 URL 列表
        String allUrlsJson = intent.getStringExtra("all_urls_json");
        if (allUrlsJson != null) {
            try {
                JSONArray arr = new JSONArray(allUrlsJson);
                fallbackUrls = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    fallbackUrls.add(arr.getString(i));
                }
                currentFallbackIndex = 0;
                Log.d(TAG, "故障转移: " + fallbackUrls.size() + " 个源");
            } catch (Exception e) {
                Log.w(TAG, "解析 all_urls_json 失败", e);
            }
        }

        // 解析分P数据
        bvid = intent.getStringExtra("bilibili_bvid");
        String episodesJson = intent.getStringExtra("bilibili_episodes");
        if (episodesJson != null && bvid != null) {
            try {
                episodesList = new JSONArray(episodesJson);
                if (episodesList.length() > 1) {
                    // 有多分P → 显示切换栏
                    long firstCid = intent.getLongExtra("bilibili_first_cid", 0);
                    currentEpisodeIndex = findEpisodeIndex(firstCid);
                    setupEpisodeControls();
                    layoutEpisodeControls.setVisibility(View.VISIBLE);
                }
            } catch (Exception ignored) {
                Log.w(TAG, "解析分P JSON 数据失败");
            }
        }

        if (title != null) {
            toolbar.setTitle(title);
        }
        updateEpisodeInfo();

        // 默认占位图可见
        tvAudioPlaceholder.setVisibility(View.VISIBLE);

        // 显示控制栏并启动自动隐藏计时
        showControls();

        // 启动并绑定服务
        if (url != null && !url.isEmpty()) {
            Intent serviceIntent = new Intent(this, MediaPlaybackService.class);
            serviceIntent.setAction("PLAY");
            serviceIntent.putExtra("audio_url", url);
            serviceIntent.putExtra("audio_title", title);
            serviceIntent.putExtra("cover_image_url", coverImageUrl);
            if (refererUrl != null) {
                serviceIntent.putExtra("referer_url", refererUrl);
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        }
        // 无论新建还是重新打开，都绑定到现有服务
        Intent bindIntent = new Intent(this, MediaPlaybackService.class);
        bindService(bindIntent, connection, BIND_AUTO_CREATE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (serviceBound && playbackService != null && playerView != null) {
            playerView.setPlayer(playbackService.getPlayer());
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (playerView != null) {
            playerView.setPlayer(null);
        }
    }

    @Override
    protected void onDestroy() {
        if (serviceBound && playbackService != null) {
            playbackService.removeStateListener(stateListener);
        }
        unbindServiceIfBound();
        autoHideHandler.removeCallbacks(autoHideRunnable);
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (isFullscreen) {
            exitFullscreen();
        } else {
            finish();
        }
    }

    private void updatePlaceholderVisibility() {
        if (playbackService == null) return;
        Player player = playbackService.getPlayer();
        if (player == null) return;

        androidx.media3.common.VideoSize vs = player.getVideoSize();
        boolean hasVideo = vs != null && vs.width > 0 && vs.height > 0;
        runOnUiThread(() -> {
            tvAudioPlaceholder.setVisibility(hasVideo ? View.GONE : View.VISIBLE);
            if (btnFullscreen != null) {
                btnFullscreen.setVisibility(hasVideo && controlsVisible ? View.VISIBLE : View.GONE);
                if (!hasVideo) isFullscreen = false;
            }
        });
    }

    private void unbindServiceIfBound() {
        if (serviceBound) {
            try {
                unbindService(connection);
            } catch (Exception ignored) {
                Log.w(TAG, "解绑 Service 失败");
            }
            serviceBound = false;
        }
    }

    // ==================== 控制栏显隐（点击切换，3秒自动隐藏） ====================

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                touchDownX = event.getX();
                touchDownY = event.getY();
                touchDownTime = System.currentTimeMillis();
                break;
            case MotionEvent.ACTION_UP:
                float dx = event.getX() - touchDownX;
                float dy = event.getY() - touchDownY;
                long dt = System.currentTimeMillis() - touchDownTime;
                if (dt < 300 && Math.abs(dx) < 20 && Math.abs(dy) < 20) {
                    toggleControls();
                }
                break;
        }
        return super.dispatchTouchEvent(event);
    }

    private void toggleControls() {
        if (controlsVisible) {
            hideControls();
        } else {
            showControls();
        }
    }

    private void showControls() {
        controlsVisible = true;
        toolbar.setVisibility(View.VISIBLE);
        if (btnFullscreen != null) {
            btnFullscreen.setVisibility(View.VISIBLE);
        }
        if (layoutEpisodeControls != null
                && episodesList != null && episodesList.length() > 1) {
            layoutEpisodeControls.setVisibility(View.VISIBLE);
        }
        if (!isFullscreen) startAutoHideTimer();
    }

    private void hideControls() {
        controlsVisible = false;
        toolbar.setVisibility(View.GONE);
        if (btnFullscreen != null) {
            btnFullscreen.setVisibility(View.GONE);
        }
        if (layoutEpisodeControls != null) {
            layoutEpisodeControls.setVisibility(View.GONE);
        }
        autoHideHandler.removeCallbacks(autoHideRunnable);
    }

    private void startAutoHideTimer() {
        autoHideHandler.removeCallbacks(autoHideRunnable);
        autoHideHandler.postDelayed(autoHideRunnable, 3000);
    }

    // ==================== 全屏切换 ====================

    private void toggleFullscreen() {
        if (isFullscreen) {
            exitFullscreen();
        } else {
            enterFullscreen();
        }
    }

    private void enterFullscreen() {
        isFullscreen = true;
        // 隐藏 toolbar 和分P栏
        toolbar.setVisibility(View.GONE);
        if (layoutEpisodeControls != null) {
            layoutEpisodeControls.setVisibility(View.GONE);
        }
        // PlayerView 填满屏幕
        playerView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        playerView.setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL);
        // 隐藏系统状态栏 + 导航栏（沉浸模式）
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        // 更新全屏按钮图标
        btnFullscreen.setImageResource(android.R.drawable.ic_menu_zoom);
    }

    private void exitFullscreen() {
        isFullscreen = false;
        // 恢复 toolbar
        toolbar.setVisibility(View.VISIBLE);
        btnFullscreen.setVisibility(View.VISIBLE);
        // 恢复 PlayerView 布局
        playerView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        playerView.setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
        // 恢复系统状态栏
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        // 更新全屏按钮图标
        btnFullscreen.setImageResource(android.R.drawable.ic_menu_zoom);
    }

    // ==================== 分P切换 ====================

    /** 设置分P切换按钮监听 */
    private void setupEpisodeControls() {
        btnPrevEpisode.setOnClickListener(v -> {
            if (episodesList != null && currentEpisodeIndex > 0) {
                switchToEpisode(currentEpisodeIndex - 1);
            }
        });
        btnNextEpisode.setOnClickListener(v -> {
            if (episodesList != null && currentEpisodeIndex < episodesList.length() - 1) {
                switchToEpisode(currentEpisodeIndex + 1);
            }
        });
        // 点击中间集数标签弹出选集列表，可直接跳转到指定集
        tvEpisodeInfo.setOnClickListener(v -> showEpisodePicker());
    }

    /** 弹出选集列表 */
    private void showEpisodePicker() {
        if (episodesList == null) return;
        int total = episodesList.length();
        String[] items = new String[total];
        for (int i = 0; i < total; i++) {
            try {
                JSONObject ep = episodesList.getJSONObject(i);
                String part = ep.optString("part", "");
                items[i] = "P" + (i + 1) + (!part.isEmpty() ? " " + part : "");
            } catch (Exception e) {
                Log.e(TAG, "构建分P列表项失败 index=" + i, e);
                items[i] = "P" + (i + 1);
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择分P")
                .setItems(items, (dialog, which) -> {
                    if (which != currentEpisodeIndex) {
                        switchToEpisode(which);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 根据 cid 查找分P索引 */
    private int findEpisodeIndex(long cid) {
        if (episodesList == null) return 0;
        for (int i = 0; i < episodesList.length(); i++) {
            try {
                if (episodesList.getJSONObject(i).optLong("cid", 0) == cid) return i;
            } catch (Exception ignored) {
                Log.w(TAG, "findEpisodeIndex 跳过异常 index=" + i);
            }
        }
        return 0;
    }

    /** 更新分P信息显示 */
    private void updateEpisodeInfo() {
        if (episodesList == null || tvEpisodeInfo == null) return;
        try {
            JSONObject ep = episodesList.getJSONObject(currentEpisodeIndex);
            String part = ep.optString("part", "");
            String info = "P" + (currentEpisodeIndex + 1) + "/" + episodesList.length();
            if (!part.isEmpty()) info += " " + part;
            tvEpisodeInfo.setText(info);
        } catch (Exception e) {
            Log.w(TAG, "updateEpisodeInfo 异常", e);
            tvEpisodeInfo.setText("");
        }
        // 更新按钮可用状态
        if (btnPrevEpisode != null) {
            btnPrevEpisode.setEnabled(currentEpisodeIndex > 0);
            btnPrevEpisode.setAlpha(currentEpisodeIndex > 0 ? 1f : 0.3f);
        }
        if (btnNextEpisode != null) {
            btnNextEpisode.setEnabled(currentEpisodeIndex < episodesList.length() - 1);
            btnNextEpisode.setAlpha(currentEpisodeIndex < episodesList.length() - 1 ? 1f : 0.3f);
        }
    }

    /** 切换到指定分P（外部调用入口，处理服务未就绪情况） */
    private void switchToEpisode(int index) {
        if (episodesList == null || index < 0 || index >= episodesList.length()) return;

        currentEpisodeIndex = index;
        updateEpisodeInfo();
        tvEpisodeInfo.setText("加载中…");

        if (playbackService == null) {
            // 服务尚未绑定，缓存请求
            pendingEpisodeIndex = index;
            return;
        }
        doSwitchEpisode(index);
    }

    /** 实际执行分P切换（playbackService 必须非 null） */
    private void doSwitchEpisode(int index) {
        final int idx = index;
        executor.execute(() -> {
            try {
                JSONObject ep = episodesList.getJSONObject(idx);
                long cid = ep.optLong("cid", 0);
                if (cid == 0) {
                    runOnUiThread(() -> tvEpisodeInfo.setText("获取失败"));
                    return;
                }

                String videoUrl = ContentTypeUtil.fetchBilibiliPlayUrlSync(bvid, cid, null);
                if (videoUrl != null) {
                    final String fUrl = videoUrl;
                    runOnUiThread(() -> {
                        String title = getIntent().getStringExtra("audio_title");
                        String referer = getIntent().getStringExtra("referer_url");
                        playbackService.play(fUrl, title, referer);
                        updateEpisodeInfo();
                    });
                } else {
                    runOnUiThread(() -> tvEpisodeInfo.setText("获取失败"));
                }
            } catch (Exception e) {
                Log.e(TAG, "切换分P失败", e);
                runOnUiThread(() -> tvEpisodeInfo.setText("切换失败"));
            }
        });
    }
}
