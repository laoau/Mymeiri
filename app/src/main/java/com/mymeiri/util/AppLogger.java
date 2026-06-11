package com.mymeiri.util;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 应用级日志记录器
 *
 * 将日志写入文件 {filesDir}/logs/mymeiri.log
 * 每条日志为 JSON 单行，包含：时间戳、日志级别、标签、消息、异常堆栈
 * 支持在设置页面的日志管理中查看和清空
 *
 * 用法：
 *   AppLogger.i("Tag", "info message");
 *   AppLogger.w("Tag", "warning message");
 *   AppLogger.e("Tag", "error message");
 *   AppLogger.e("Tag", "error message", exception);
 */
public class AppLogger {

    private static final String TAG = "AppLogger";
    private static final String LOG_DIR = "logs";
    private static final String LOG_FILE = "mymeiri.log";
    private static final int MAX_LOG_LINES = 3000;

    private static final SimpleDateFormat DATE_FORMAT =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault());
    private static final Gson GSON = AppGson.get();

    /** 未读错误计数，用于底部导航小红点 */
    private static final AtomicInteger unreadErrorCount = new AtomicInteger(0);
    private static Runnable onNewErrorCallback;

    /** 日志级别 */
    public static final String LEVEL_INFO = "INFO";
    public static final String LEVEL_WARN = "WARN";
    public static final String LEVEL_ERROR = "ERROR";

    private static File logFile;
    private static boolean initialized = false;

    private AppLogger() {}

    /**
     * 初始化日志系统，在 MyApplication.onCreate() 中调用
     */
    public static void init(Context context) {
        File dir = new File(context.getFilesDir(), LOG_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        logFile = new File(dir, LOG_FILE);
        initialized = true;
        i(TAG, "日志系统初始化完成: " + logFile.getAbsolutePath());
    }

    /**
     * 写一条 INFO 级别日志
     */
    public static void i(String tag, String message) {
        writeLog(LEVEL_INFO, tag, message, null);
    }

    /**
     * 写一条 WARN 级别日志
     */
    public static void w(String tag, String message) {
        writeLog(LEVEL_WARN, tag, message, null);
    }

    /**
     * 写一条 WARN 级别日志（含异常堆栈）
     */
    public static void w(String tag, String message, Throwable throwable) {
        writeLog(LEVEL_WARN, tag, message, throwable);
    }

    /**
     * 写一条 ERROR 级别日志（无异常对象）
     */
    public static void e(String tag, String message) {
        writeLog(LEVEL_ERROR, tag, message, null);
    }

    /**
     * 写一条 ERROR 级别日志（含异常堆栈）
     */
    public static void e(String tag, String message, Throwable throwable) {
        writeLog(LEVEL_ERROR, tag, message, throwable);
    }

    /**
     * 写入日志到文件
     */
    private static synchronized void writeLog(String level, String tag,
                                               String message, Throwable throwable) {
        if (!initialized || logFile == null) {
            // 回退到 Android Logcat
            if (LEVEL_ERROR.equals(level)) {
                Log.e(tag, message, throwable);
            } else if (LEVEL_WARN.equals(level)) {
                if (throwable != null) {
                    Log.w(tag, message, throwable);
                } else {
                    Log.w(tag, message);
                }
            } else {
                Log.i(tag, message);
            }
            return;
        }

        try {
            Map<String, Object> entry = new HashMap<>();
            entry.put("time", DATE_FORMAT.format(new Date()));
            entry.put("level", level);
            entry.put("tag", tag);
            entry.put("msg", message);

            if (throwable != null) {
                StringBuilder sb = new StringBuilder();
                sb.append(throwable.getClass().getName())
                  .append(": ")
                  .append(throwable.getMessage() != null ? throwable.getMessage() : "")
                  .append("\n");
                for (StackTraceElement ste : throwable.getStackTrace()) {
                    sb.append("\tat ").append(ste.toString()).append("\n");
                }
                // 最多保留 50 行堆栈
                entry.put("stack", sb.toString());
            }

            String jsonLine = GSON.toJson(entry) + "\n";

            // 追加写入
            FileOutputStream fos = new FileOutputStream(logFile, true);
            OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            writer.write(jsonLine);
            writer.flush();
            writer.close();

            // 控制文件大小：超过上限时裁剪前半部分
            trimLogFile();

            // 未读错误计数
            if (LEVEL_ERROR.equals(level)) {
                unreadErrorCount.incrementAndGet();
                if (onNewErrorCallback != null) onNewErrorCallback.run();
            }

            // 同时在 Logcat 输出
            if (LEVEL_ERROR.equals(level)) {
                Log.e(tag, message, throwable);
            } else if (LEVEL_WARN.equals(level)) {
                if (throwable != null) {
                    Log.w(tag, message, throwable);
                } else {
                    Log.w(tag, message);
                }
            } else {
                Log.i(tag, message);
            }

        } catch (IOException e) {
            Log.e(TAG, "写入日志文件失败", e);
        }
    }

    /**
     * 若日志行数超过上限，删除前半部分
     */
    private static void trimLogFile() {
        try {
            List<String> lines = new ArrayList<>();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new java.io.FileInputStream(logFile), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
            reader.close();

            if (lines.size() > MAX_LOG_LINES) {
                int removeCount = lines.size() - MAX_LOG_LINES;
                List<String> remaining = lines.subList(removeCount, lines.size());
                FileOutputStream fos = new FileOutputStream(logFile, false);
                OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
                for (String l : remaining) {
                    writer.write(l);
                    writer.write("\n");
                }
                writer.flush();
                writer.close();

                Log.d(TAG, "日志文件已裁剪，移除 " + removeCount + " 行");
            }
        } catch (IOException e) {
            Log.e(TAG, "裁剪日志文件失败", e);
        }
    }

    /**
     * 读取所有日志记录
     *
     * @return 日志条目列表，按时间从新到旧排列
     */
    public static List<Map<String, Object>> readLogs() {
        List<Map<String, Object>> result = new ArrayList<>();
        if (!initialized || logFile == null || !logFile.exists()) {
            return result;
        }

        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new java.io.FileInputStream(logFile), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                try {
                    Map<String, Object> entry = GSON.fromJson(
                            line,
                            new TypeToken<Map<String, Object>>() {}.getType()
                    );
                    if (entry != null) {
                        result.add(entry);
                    }
                } catch (Exception ignored) {
                    // 某行解析失败则跳过
                }
            }
            reader.close();
        } catch (IOException e) {
            Log.e(TAG, "读取日志文件失败", e);
        }

        // 从新到旧排列
        List<Map<String, Object>> reversed = new ArrayList<>();
        for (int i = result.size() - 1; i >= 0; i--) {
            reversed.add(result.get(i));
        }
        return reversed;
    }

    /**
     * 清空所有日志
     */
    public static void clearLogs() {
        if (!initialized || logFile == null) return;
        try {
            FileOutputStream fos = new FileOutputStream(logFile, false);
            fos.close();
            i(TAG, "日志已清空");
        } catch (IOException e) {
            Log.e(TAG, "清空日志文件失败", e);
        }
    }

    /**
     * 获取日志条目总数
     */
    public static int getLogCount() {
        if (!initialized || logFile == null || !logFile.exists()) {
            return 0;
        }
        int count = 0;
        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new java.io.FileInputStream(logFile), StandardCharsets.UTF_8));
            while (reader.readLine() != null) {
                count++;
            }
            reader.close();
        } catch (IOException e) {
            Log.e(TAG, "统计日志行数失败", e);
        }
        return count;
    }

    /**
     * 获取日志文件大小（字节）
     */
    public static long getLogFileSize() {
        if (!initialized || logFile == null || !logFile.exists()) {
            return 0;
        }
        return logFile.length();
    }

    /**
     * 获取未读错误数，用于底部导航小红点提醒
     */
    public static int getUnreadErrorCount() {
        return unreadErrorCount.get();
    }

    /**
     * 清空未读错误计数（用户查看日志后调用）
     */
    public static void clearUnreadErrors() {
        unreadErrorCount.set(0);
        if (onNewErrorCallback != null) onNewErrorCallback.run();
    }

    /**
     * 设置新错误回调（用于 MainActivity 更新底部导航小红点）
     */
    public static void setOnNewErrorCallback(Runnable callback) {
        onNewErrorCallback = callback;
    }

    /**
     * 清除新错误回调
     */
    public static void clearOnNewErrorCallback() {
        onNewErrorCallback = null;
    }
}
