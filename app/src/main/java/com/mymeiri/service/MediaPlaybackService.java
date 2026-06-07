package com.mymeiri.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import com.mymeiri.AudioPlayerActivity;
import com.mymeiri.R;
import com.mymeiri.util.AppLogger;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 媒体播放前台服务 - 在后台继续播放音频/视频
 * Activity 绑定到本服务，共享同一个 ExoPlayer 实例
 * 播放时显示通知，可控制暂停/继续
 */
public class MediaPlaybackService extends Service {

    private static final String TAG = "MediaPlayback";
    private static final int NOTIFICATION_ID = 1001;
    private static final String CHANNEL_ID = "media_playback";

    /** Binder - 供 Activity 绑定获取服务实例 */
    private final IBinder binder = new LocalBinder();

    /** ExoPlayer 媒体播放器 */
    private ExoPlayer player;
    /** 数据源工厂（支持动态更新请求头） */
    private DefaultHttpDataSource.Factory dataSourceFactory;
    /** 当前播放的 URL */
    private String currentUrl;
    /** 当前播放的标题 */
    private String currentTitle;
    /** 当前播放的封面图 URL */
    private String currentCoverUrl;
    /** 当前播放的来源页面 URL（用于列表高亮） */
    private String currentPageUrl;
    /** 真实播放状态（区分 ExoPlayer 的 STATE_READY 用于 UI） */
    @Player.State
    private int playbackState = Player.STATE_IDLE;

    /** 播放状态变化监听器列表（MainActivity、AudioPlayerActivity 各自注册） */
    private final List<OnStateChangeListener> stateListeners = new CopyOnWriteArrayList<>();

    public interface OnStateChangeListener {
        void onStateChanged(@Player.State int state, boolean isPlaying);
        void onError(String message);
    }

    public void addStateListener(OnStateChangeListener listener) {
        if (!stateListeners.contains(listener)) {
            stateListeners.add(listener);
        }
    }

    public void removeStateListener(OnStateChangeListener listener) {
        stateListeners.remove(listener);
    }

    public class LocalBinder extends Binder {
        public MediaPlaybackService getService() { return MediaPlaybackService.this; }
    }

    /** 静态：供 Fragment 直接读取当前播放的页面 URL（用于列表高亮） */
    private static String sCurrentPageUrl;

    public static String getStaticCurrentPageUrl() {
        return sCurrentPageUrl;
    }

    private void updateStaticPageUrl() {
        sCurrentPageUrl = currentPageUrl;
    }

    // ==================== 生命周期 ====================

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        initPlayer();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;

        String action = intent.getAction();
        if ("PLAY".equals(action)) {
            String url = intent.getStringExtra("audio_url");
            String title = intent.getStringExtra("audio_title");
            String refererUrl = intent.getStringExtra("referer_url");
            currentCoverUrl = intent.getStringExtra("cover_image_url");
            if (url != null) play(url, title, refererUrl);
        } else if ("PAUSE".equals(action)) {
            pause();
        } else if ("STOP".equals(action)) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        if (player != null) {
            player.stop();
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    // ==================== 播放控制 ====================

    /** 播放媒体流 */
    public void play(String url, String title) {
        play(url, title, null);
    }

    /** 播放媒体流（带 Referer 来源页） */
    public void play(String url, String title, String refererUrl) {
        currentUrl = url;
        currentTitle = title != null ? title : "正在播放";
        currentPageUrl = refererUrl;
        updateStaticPageUrl();

        // Referer 优先级：传入的来源页 > URL 域名推断 > 默认
        String referer;
        if (refererUrl != null && !refererUrl.isEmpty()) {
            referer = refererUrl;
        } else if (url != null && (url.contains("bilivideo") || url.contains("bilibili"))) {
            referer = "https://www.bilibili.com/";
        } else if (url != null && url.contains("ximalaya")) {
            referer = "https://www.ximalaya.com/";
        } else {
            // 兜底：用视频 URL 本身作为 Referer
            referer = url;
        }
        java.util.Map<String, String> reqProps = new java.util.HashMap<>();
        reqProps.put("User-Agent",
                "Mozilla/5.0 (Linux; Android 14) WebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.6099.144 Mobile Safari/537.36");
        reqProps.put("Referer", referer);
        if (dataSourceFactory != null) {
            dataSourceFactory.setDefaultRequestProperties(reqProps);
        }

        Log.d(TAG, "播放URL: " + url);
        Log.d(TAG, "Referer: " + referer);
        AppLogger.i(TAG, "播放URL: " + url);

        player.stop();
        MediaItem mediaItem = MediaItem.fromUri(url);
        player.setMediaItem(mediaItem);
        player.prepare();
        player.play();

        // 启动前台服务（显示通知）
        startForeground(NOTIFICATION_ID, buildNotification(true));
    }

    /** 暂停 */
    public void pause() {
        if (player != null && player.isPlaying()) {
            player.pause();
        }
    }

    /** 继续 */
    public void resume() {
        if (player != null && playbackState == Player.STATE_READY) {
            player.play();
        }
    }

    /** 停止并释放 */
    public void stopPlayback() {
        if (player != null) {
            player.stop();
        }
        sCurrentPageUrl = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    /** 是否正在播放 */
    public boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    /** 获取 ExoPlayer 实例（供 Activity 的 PlayerView 绑定） */
    public ExoPlayer getPlayer() {
        return player;
    }

    /** 服务是否处于活跃状态（播放或暂停） */
    public boolean isActive() {
        return player != null && playbackState != Player.STATE_IDLE
                && playbackState != Player.STATE_ENDED;
    }

    /** 获取当前播放标题 */
    public String getCurrentTitle() {
        return currentTitle;
    }

    /** 获取当前播放封面图 URL */
    public String getCoverUrl() {
        return currentCoverUrl;
    }

    /** 获取当前播放的来源页面 URL（用于列表高亮） */
    public String getCurrentPageUrl() {
        return currentPageUrl;
    }

    /** 获取当前播放进度（毫秒） */
    public long getCurrentPosition() {
        return player != null ? player.getCurrentPosition() : 0;
    }

    /** 获取媒体总时长（毫秒） */
    public long getDuration() {
        return player != null ? player.getDuration() : 0;
    }

    // ==================== 初始化 ====================

    private void initPlayer() {
        Map<String, String> requestProperties = new java.util.HashMap<>();
        requestProperties.put("User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.6099.144 Mobile Safari/537.36");
        requestProperties.put("Referer", "https://www.ximalaya.com/");

        dataSourceFactory = new DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(requestProperties)
                .setAllowCrossProtocolRedirects(true);

        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(dataSourceFactory))
                .build();

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                playbackState = state;
                boolean isPlaying = player != null && player.isPlaying();

                // 更新通知（播放/暂停图标切换）
                if (state == Player.STATE_READY || state == Player.STATE_BUFFERING) {
                    Notification notification = buildNotification(isPlaying);
                    NotificationManager nm = getSystemService(NotificationManager.class);
                    if (nm != null) nm.notify(NOTIFICATION_ID, notification);
                }

                // 通知所有监听器
                for (OnStateChangeListener l : stateListeners) {
                    l.onStateChanged(state, isPlaying);
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                // 播放状态变化时更新通知
                Notification notification = buildNotification(isPlaying);
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null) nm.notify(NOTIFICATION_ID, notification);

                // 通知所有监听器
                for (OnStateChangeListener l : stateListeners) {
                    l.onStateChanged(playbackState, isPlaying);
                }
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                Log.e(TAG, "播放错误: " + error.getLocalizedMessage());
                AppLogger.e(TAG, "播放错误: " + error.getLocalizedMessage(), error);
                for (OnStateChangeListener l : stateListeners) {
                    l.onError(error.getLocalizedMessage());
                }
            }
        });
    }

    // ==================== 通知 ====================

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "媒体播放",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("音频/视频播放控制");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(boolean isPlaying) {
        // 点击通知回到播放页
        Intent intent = new Intent(this, AudioPlayerActivity.class);
        intent.putExtra("audio_url", currentUrl);
        intent.putExtra("audio_title", currentTitle);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // 暂停/播放 action
        String action = isPlaying ? "PAUSE" : "PLAY";
        int icon = isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play;
        String label = isPlaying ? "暂停" : "播放";
        Intent actionIntent = new Intent(this, MediaPlaybackService.class);
        actionIntent.setAction(action);
        actionIntent.putExtra("audio_url", currentUrl);
        actionIntent.putExtra("audio_title", currentTitle);
        PendingIntent actionPendingIntent = PendingIntent.getService(
                this, 1, actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // 停止 action
        Intent stopIntent = new Intent(this, MediaPlaybackService.class);
        stopIntent.setAction("STOP");
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this, 2, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String status = isPlaying ? "正在播放" : "已暂停";

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(currentTitle != null ? currentTitle : "媒体播放")
                .setContentText(status)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(isPlaying)
                .setContentIntent(contentIntent)
                .addAction(icon, label, actionPendingIntent)
                .addAction(android.R.drawable.ic_media_ff, "停止", stopPendingIntent)
                .build();
    }
}
