package com.mymeiri;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.Player;
import androidx.media3.ui.PlayerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.mymeiri.service.MediaPlaybackService;

/**
 * 媒体播放页面 - 绑定到 MediaPlaybackService 实现后台播放
 * 按 Home 键后服务在后台继续播放，通知栏可控制暂停/停止
 */
public class AudioPlayerActivity extends AppCompatActivity {

    private PlayerView playerView;
    private TextView tvAudioPlaceholder;
    private MaterialToolbar toolbar;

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
            runOnUiThread(() ->
                    Toast.makeText(AudioPlayerActivity.this,
                            message, Toast.LENGTH_SHORT).show());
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

        playerView = findViewById(R.id.player_view);
        tvAudioPlaceholder = findViewById(R.id.tv_audio_placeholder);
        toolbar = findViewById(R.id.toolbar);

        toolbar.setNavigationOnClickListener(v -> finish());

        String url = getIntent().getStringExtra("audio_url");
        String title = getIntent().getStringExtra("audio_title");
        String refererUrl = getIntent().getStringExtra("referer_url");
        if (title != null) {
            toolbar.setTitle(title);
        }

        // 默认占位图可见
        tvAudioPlaceholder.setVisibility(View.VISIBLE);

        // 启动并绑定服务
        if (url != null && !url.isEmpty()) {
            Intent serviceIntent = new Intent(this, MediaPlaybackService.class);
            serviceIntent.setAction("PLAY");
            serviceIntent.putExtra("audio_url", url);
            serviceIntent.putExtra("audio_title", title);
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
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        finish();
    }

    private void updatePlaceholderVisibility() {
        if (playbackService == null) return;
        Player player = playbackService.getPlayer();
        if (player == null) return;

        androidx.media3.common.VideoSize vs = player.getVideoSize();
        boolean hasVideo = vs != null && vs.width > 0 && vs.height > 0;
        runOnUiThread(() ->
                tvAudioPlaceholder.setVisibility(hasVideo ? View.GONE : View.VISIBLE));
    }

    private void unbindServiceIfBound() {
        if (serviceBound) {
            try {
                unbindService(connection);
            } catch (Exception ignored) {}
            serviceBound = false;
        }
    }
}
