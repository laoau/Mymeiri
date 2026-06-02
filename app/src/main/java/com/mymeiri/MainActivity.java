package com.mymeiri;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.ui.NavigationUI;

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
    }

    // ==================== 迷你播放器控制 ====================

    /** 更新迷你播放器显示 */
    private void updateMiniPlayer(boolean isPlaying) {
        if (playbackService == null || !playbackService.isActive()) {
            binding.miniPlayer.setVisibility(View.GONE);
            return;
        }

        binding.miniPlayer.setVisibility(View.VISIBLE);
        binding.tvMiniTitle.setText(playbackService.getCurrentTitle());
        binding.btnMiniPlayPause.setImageResource(
                isPlaying ? R.drawable.ic_pause : R.drawable.ic_play_arrow);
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
    }

    /** 打开播放页面（传标题不传 URL，AudioPlayerActivity 仅绑定不重新播放） */
    private void openPlayer() {
        if (playbackService == null) return;
        Intent intent = new Intent(this, AudioPlayerActivity.class);
        intent.putExtra("audio_title", playbackService.getCurrentTitle());
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(intent);
    }
}
