package com.mymeiri.util;

import com.google.gson.Gson;

/**
 * 全局共享的 Gson 单例
 *
 * 项目中各模块（CrawlResultCache、RuleViewModel、CrawlExecutor 等）
 * 都通过此单例获取 Gson 实例，避免重复创建造成 TypeAdapter 缓存浪费。
 */
public class AppGson {

    private static final Gson INSTANCE = new Gson();

    public static Gson get() {
        return INSTANCE;
    }

    private AppGson() {}
}
