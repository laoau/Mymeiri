package com.mymeiri;

import android.app.Application;
import android.content.Context;

import com.mymeiri.util.AppLogger;

/**
 * 全局 Application - 提供 Application 级 Context
 *
 * 静态 Context 引用在 Android 中常用于工具类（如 CrawlResultCache）获取全局 Context。
 * Application 对象在进程生命周期内始终存在，不会泄漏 Activity/View 引用，属于安全用法。
 *
 * ⚠️ 注意：getContext() 必须在 Application.onCreate() 执行后才能调用。
 *   CrawlResultCache 等工具类只在运行时访问（非初始化阶段），因此安全。
 */
public class MyApplication extends Application {

    private static Context context;

    @Override
    public void onCreate() {
        super.onCreate();
        context = getApplicationContext();
        // 初始化应用级日志系统
        AppLogger.init(this);
    }

    /**
     * 获取 Application 级别的 Context
     * @return Application Context，若 onCreate 尚未执行则返回 null
     */
    public static Context getContext() {
        return context;
    }
}
