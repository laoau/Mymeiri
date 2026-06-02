package com.mymeiri.rule;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mymeiri.MyApplication;
import com.mymeiri.ui.fragment1.NewsItem;
import com.mymeiri.util.AppGson;
import com.mymeiri.util.AppLogger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 爬虫结果持久化缓存 - 保存首页 Tab 数据的结构
 * 数据存到 SharedPreferences，重启 App 不丢失
 * 供 Fragment1 读取并添加到 ViewPager2
 */
public class CrawlResultCache {

    private static final String PREFS_NAME = "home_tabs";
    private static final String KEY_DATA = "tabs_data";

    private static SharedPreferences prefs;
    private static final Gson gson = AppGson.get();

    /** 确保 prefs 已初始化 */
    private static SharedPreferences prefs() {
        if (prefs == null) {
            Context ctx = MyApplication.getContext();
            if (ctx == null) {
                throw new IllegalStateException(
                        "MyApplication.onCreate() 尚未执行，无法访问 Context");
            }
            prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }
        return prefs;
    }

    /**
     * 存储一条爬虫结果
     * @param tabName Tab 标题
     * @param items   新闻列表
     */
    public static void put(String tabName, List<NewsItem> items) {
        if (tabName == null || items == null) return;
        Map<String, List<NewsItem>> all = getAllInternal();
        all.put(tabName, new ArrayList<>(items));
        saveAll(all);
    }

    /**
     * 获取所有缓存的 Tab 数据（插入顺序）
     */
    public static Map<String, List<NewsItem>> getAll() {
        return getAllInternal();
    }

    /** 获取指定 Tab 的数据 */
    public static List<NewsItem> get(String tabName) {
        return getAllInternal().get(tabName);
    }

    /** 检查是否有数据 */
    public static boolean hasData() {
        return !getAllInternal().isEmpty();
    }

    /** 移除指定 Tab */
    public static void remove(String tabName) {
        if (tabName == null) return;
        Map<String, List<NewsItem>> all = getAllInternal();
        all.remove(tabName);
        saveAll(all);
    }

    /** 清空全部 */
    public static void clear() {
        prefs().edit().remove(KEY_DATA).apply();
    }

    private static Map<String, List<NewsItem>> getAllInternal() {
        String json = prefs().getString(KEY_DATA, "{}");
        try {
            java.lang.reflect.Type type = new TypeToken<LinkedHashMap<String, List<NewsItem>>>() {}.getType();
            Map<String, List<NewsItem>> result = gson.fromJson(json, type);
            return result != null ? result : new LinkedHashMap<>();
        } catch (Exception e) {
            AppLogger.w("CrawlCache", "读取缓存失败，返回空数据");
            return new LinkedHashMap<>();
        }
    }

    private static void saveAll(Map<String, List<NewsItem>> all) {
        prefs().edit().putString(KEY_DATA, gson.toJson(all)).apply();
    }
}
