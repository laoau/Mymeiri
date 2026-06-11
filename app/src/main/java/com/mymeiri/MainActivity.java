package com.mymeiri;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.ui.NavigationUI;

import com.bumptech.glide.Glide;
import com.google.android.material.badge.BadgeDrawable;
import com.mymeiri.databinding.ActivityMainBinding;
import com.mymeiri.service.MediaPlaybackService;
import com.mymeiri.util.AppLogger;

/**
 * 应用主入口 Activity
 * 底部导航栏 + NavController + NavigationUI 管理三个 Fragment 的切换
 * 绑定 MediaPlaybackService 以显示迷你播放器
 */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    private MediaPlaybackService playbackService;
    private boolean serviceBound;

    /** 进度条定时更新 */
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (playbackService != null && playbackService.isActive()) {
                long pos = playbackService.getCurrentPosition();
                long dur = playbackService.getDuration();
                if (dur > 0) {
                    binding.miniProgressBar.setProgress((int) (pos * 100 / dur));
                }
                binding.tvMiniTime.setText(formatTime(pos) + " / " + formatTime(dur));
                progressHandler.postDelayed(this, 200);
            }
        }
    };

    /** 播放状态监听器 - 更新迷你播放器 UI */
    private final MediaPlaybackService.OnStateChangeListener stateListener =
            new MediaPlaybackService.OnStateChangeListener() {
        @Override
        public void onStateChanged(int state, boolean isPlaying) {
            runOnUiThread(() -> updateMiniPlayer(isPlaying));
        }

        @Override
        public void onError(String message) {
            // 迷你播放器不需要处理错误
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            MediaPlaybackService.LocalBinder binder = (MediaPlaybackService.LocalBinder) service;
            playbackService = binder.getService();
            serviceBound = true;
            playbackService.addStateListener(stateListener);
            updateMiniPlayer(playbackService.isPlaying());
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

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // 将底部导航栏与 Fragment 跳转关联起来
        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
        NavigationUI.setupWithNavController(binding.navView, navController);

        
        updateErrorBadge();

        // 迷你播放器 - 点击打开播放页面
        binding.miniPlayer.setOnClickListener(v -> openPlayer());

        // 播放/暂停按钮
        binding.btnMiniPlayPause.setOnClickListener(v -> togglePlayPause());

        // 关闭按钮
        binding.btnMiniClose.setOnClickListener(v -> stopPlayback());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 绑定服务（检查是否有后台播放）
        Intent intent = new Intent(this, MediaPlaybackService.class);
        bindService(intent, connection, BIND_AUTO_CREATE);

        
        AppLogger.setOnNewErrorCallback(this::updateErrorBadge);
        updateErrorBadge();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (serviceBound && playbackService != null) {
            playbackService.removeStateListener(stateListener);
        }
        if (serviceBound) {
            try {
                unbindService(connection);
            } catch (Exception ignored) {
                AppLogger.w("MainActivity", "解绑 MediaPlaybackService 失败");
            }
            serviceBound = false;
        }
        playbackService = null;

        AppLogger.clearOnNewErrorCallback();
    }

    // ==================== 迷你播放器控制 ====================

    /** 更新迷你播放器显示 */
    private void updateMiniPlayer(boolean isPlaying) {
        if (playbackService == null || !playbackService.isActive()) {
            binding.miniPlayer.setVisibility(View.GONE);
            stopProgressTracking();
            updateFragmentConstraints(false);
            return;
        }

        binding.miniPlayer.setVisibility(View.VISIBLE);
        updateFragmentConstraints(true);
        binding.tvMiniTitle.setText(playbackService.getCurrentTitle());
        binding.tvMiniTitle.setSelected(true);
        binding.btnMiniPlayPause.setImageResource(
                isPlaying ? R.drawable.ic_pause : R.drawable.ic_play_arrow);

        // 加载封面图，没有则用音乐图标兜底
        String coverUrl = playbackService.getCoverUrl();
        if (coverUrl != null && !coverUrl.isEmpty()) {
            binding.ivMiniCover.setColorFilter(null);
            Glide.with(binding.ivMiniCover)
                    .load(coverUrl)
                    .placeholder(R.drawable.ic_music_note)
                    .error(R.drawable.ic_music_note)
                    .centerCrop()
                    .into(binding.ivMiniCover);
        } else {
            binding.ivMiniCover.setColorFilter(getResources().getColor(R.color.primary));
            binding.ivMiniCover.setImageResource(R.drawable.ic_music_note);
        }

        // 重置进度条
        binding.miniProgressBar.setProgress(0);
        startProgressTracking();
    }

    /** 启动进度条轮询 */
    private void startProgressTracking() {
        progressHandler.removeCallbacks(progressRunnable);
        progressHandler.post(progressRunnable);
    }

    /** 停止进度条轮询 */
    private void stopProgressTracking() {
        progressHandler.removeCallbacks(progressRunnable);
    }

    /** 切换播放/暂停 */
    private void togglePlayPause() {
        if (playbackService == null) return;
        if (playbackService.isPlaying()) {
            playbackService.pause();
        } else {
            playbackService.resume();
        }
    }

    /** 停止播放并隐藏迷你播放器 */
    private void stopPlayback() {
        if (playbackService != null) {
            playbackService.stopPlayback();
        }
        binding.miniPlayer.setVisibility(View.GONE);
        updateFragmentConstraints(false);
    }

    /** 打开播放页面（传标题不传 URL，AudioPlayerActivity 仅绑定不重新播放） */
    private void openPlayer() {
        if (playbackService == null) return;
        Intent intent = new Intent(this, AudioPlayerActivity.class);
        intent.putExtra("audio_title", playbackService.getCurrentTitle());
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(intent);
    }

    /** 毫秒 → mm:ss */
    private static String formatTime(long millis) {
        long totalSec = millis / 1000;
        long min = totalSec / 60;
        long sec = totalSec % 60;
        return String.format("%02d:%02d", min, sec);
    }

    /**
     * 迷你播放器显示/隐藏时，动态调整 Fragment 容器底部约束
     * 播放器显示 → Fragment 底部约束到播放器顶部
     * 播放器隐藏 → Fragment 底部直接约束到底部导航栏顶部
     */
    private void updateFragmentConstraints(boolean playerVisible) {
        View navHost = findViewById(R.id.nav_host_fragment_activity_main);
        if (navHost == null) return;

        ConstraintLayout.LayoutParams params =
                (ConstraintLayout.LayoutParams) navHost.getLayoutParams();

        if (playerVisible) {
            params.bottomToTop = R.id.mini_player;
            params.bottomMargin = 0;
        } else {
            params.bottomToTop = R.id.nav_view;
            params.bottomMargin = 0;
        }

        navHost.setLayoutParams(params);
    }

    /**
     * 更新底部导航「设置」tab 的小红点
     * 有未读错误时显示带数字的 Badge，否则隐藏
     */
    private void updateErrorBadge() {
        int errorCount = AppLogger.getUnreadErrorCount();
        BadgeDrawable badge = binding.navView.getOrCreateBadge(R.id.navigation_fragment3);
        if (errorCount > 0) {
            badge.setVisible(true);
            badge.setNumber(errorCount);
        } else {
            badge.setVisible(false);
        }
    }
}
