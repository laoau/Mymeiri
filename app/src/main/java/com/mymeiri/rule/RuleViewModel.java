package com.mymeiri.rule;

import android.app.Application;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import com.mymeiri.util.AppGson;

import java.util.ArrayList;
import java.util.List;

/**
 * 规则数据管理 - 基于 SharedPreferences + Gson 实现本地持久化
 * 继承 AndroidViewModel，能感知 Application 生命周期，旋转屏幕不丢失数据
 * 数据存储路径：SharedPreferences 文件名为 crawl_rules.xml
 */
public class RuleViewModel extends AndroidViewModel {

    /** SharedPreferences 文件名 */
    private static final String PREFS_NAME = "crawl_rules";
    /** 存储规则列表的 key */
    private static final String KEY_RULES = "rules_list";

    /** SharedPreferences 实例 */
    private final SharedPreferences prefs;
    /** Gson 序列化工具 */
    private final Gson gson;
    /** 规则列表 LiveData，驱动 UI 更新 */
    private final MutableLiveData<List<CrawlRule>> rulesLiveData;

    /** 构造方法：初始化 SharedPreferences 并加载已有规则 */
    public RuleViewModel(@NonNull Application application) {
        super(application);
        prefs = application.getSharedPreferences(PREFS_NAME, Application.MODE_PRIVATE);
        gson = AppGson.get();
        rulesLiveData = new MutableLiveData<>();
        loadRules();
    }

    /** 返回所有规则的 LiveData（供 UI 观察） */
    public LiveData<List<CrawlRule>> getAllRules() {
        return rulesLiveData;
    }

    /** 从 SharedPreferences 加载规则 */
    private void loadRules() {
        String json = prefs.getString(KEY_RULES, "[]");
        List<CrawlRule> rules = gson.fromJson(json,
                new TypeToken<List<CrawlRule>>(){}.getType());
        if (rules == null) rules = new ArrayList<>();
        rulesLiveData.setValue(rules);
    }

    /** 保存到 SharedPreferences（JSON 格式），同时通知 LiveData 更新 */
    private void saveRules(List<CrawlRule> rules) {
        String json = gson.toJson(rules);
        prefs.edit().putString(KEY_RULES, json).apply();
        rulesLiveData.setValue(rules);
    }

    /** 插入新规则：自动分配自增 ID */
    public void insert(CrawlRule rule) {
        List<CrawlRule> rules = getCurrentRules();
        // 找出当前最大 ID，新规则 ID = maxId + 1（保证自增不重复）
        int maxId = 0;
        for (CrawlRule r : rules) {
            if (r.getId() > maxId) maxId = r.getId();
        }
        rule.setId(maxId + 1);
        rules.add(rule);
        saveRules(rules);
    }

    /** 更新规则 */
    public void update(CrawlRule rule) {
        List<CrawlRule> rules = getCurrentRules();
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).getId() == rule.getId()) {
                rules.set(i, rule);
                break;
            }
        }
        saveRules(rules);
    }

    /** 删除规则 */
    public void delete(CrawlRule rule) {
        List<CrawlRule> rules = getCurrentRules();
        rules.removeIf(r -> r.getId() == rule.getId());
        saveRules(rules);
    }

    /** 复制规则（深拷贝）：通过 Gson 序列化再反序列化实现完全独立拷贝，ID 重新自增 */
    public void duplicate(CrawlRule rule) {
        List<CrawlRule> rules = getCurrentRules();
        int maxId = 0;
        for (CrawlRule r : rules) {
            if (r.getId() > maxId) maxId = r.getId();
        }
        // 通过 Gson 深拷贝
        String json = gson.toJson(rule);
        CrawlRule copy = gson.fromJson(json, CrawlRule.class);
        copy.setId(maxId + 1);
        copy.setName(rule.getName() + " (副本)");
        copy.setEnabled(false);
        copy.setRunCount(0);
        copy.setLastRunTime(0);
        copy.setLastRunSummary(null);
        rules.add(copy);
        saveRules(rules);
    }

    /** 根据关键词搜索规则 */
    public LiveData<List<CrawlRule>> search(String keyword) {
        MutableLiveData<List<CrawlRule>> result = new MutableLiveData<>();
        List<CrawlRule> all = getCurrentRules();
        if (keyword == null || keyword.trim().isEmpty()) {
            result.setValue(all);
            return result;
        }
        String kw = keyword.trim().toLowerCase();
        List<CrawlRule> filtered = new ArrayList<>();
        for (CrawlRule rule : all) {
            if (rule.getName().toLowerCase().contains(kw) ||
                    rule.getUrl().toLowerCase().contains(kw) ||
                    (rule.getTargetTab() != null && rule.getTargetTab().toLowerCase().contains(kw))) {
                filtered.add(rule);
            }
        }
        result.setValue(filtered);
        return result;
    }

    /**
     * 从 JSON 导入规则
     * @param jsonArray JSON 数组字符串，每项是一个 CrawlRule 的字段
     * @return ImportResult，包含成功导入数和跳过数
     */
    public ImportResult importFromJson(String jsonArray) {
        List<CrawlRule> imported;
        try {
            imported = gson.fromJson(jsonArray,
                    new TypeToken<List<CrawlRule>>(){}.getType());
        } catch (Exception e) {
            return new ImportResult(0, 0, "JSON 解析失败: " + e.getMessage());
        }
        if (imported == null || imported.isEmpty()) {
            return new ImportResult(0, 0, "JSON 中没有任何规则");
        }

        List<CrawlRule> rules = getCurrentRules();
        int maxId = 0;
        for (CrawlRule r : rules) {
            if (r.getId() > maxId) maxId = r.getId();
        }

        // 构建已有规则的唯一标识集合（name + url 作为去重依据）
        java.util.HashSet<String> existingKeys = new java.util.HashSet<>();
        for (CrawlRule r : rules) {
            existingKeys.add(makeDedupKey(r.getName(), r.getUrl()));
        }

        int success = 0;
        int skipped = 0;
        for (CrawlRule rule : imported) {
            // 校验必填字段
            if (rule.getName() == null || rule.getName().trim().isEmpty()
                    || rule.getUrl() == null || rule.getUrl().trim().isEmpty()
                    || rule.getItemSelector() == null || rule.getItemSelector().trim().isEmpty()
                    || rule.getTitleSelector() == null || rule.getTitleSelector().trim().isEmpty()
                    || rule.getLinkSelector() == null || rule.getLinkSelector().trim().isEmpty()) {
                skipped++;
                continue;
            }
            // 去重检查：基于 name + url 判断是否与已有规则重复
            String key = makeDedupKey(rule.getName(), rule.getUrl());
            if (existingKeys.contains(key)) {
                skipped++;
                continue;
            }
            existingKeys.add(key);
            // 重置运行时状态
            rule.setId(++maxId);
            rule.setRunCount(0);
            rule.setLastRunTime(0);
            rule.setLastRunSummary(null);
            // 默认 selectorType
            if (rule.getSelectorType() == null || rule.getSelectorType().trim().isEmpty()) {
                rule.setSelectorType("css");
            }
            // 默认 enabled
            rule.setEnabled(false);
            rules.add(rule);
            success++;
        }

        if (success > 0) {
            saveRules(rules);
        }

        return new ImportResult(success, skipped, null);
    }

    /** 生成去重标识：name + url 拼接，忽略首尾空格和大小写 */
    private static String makeDedupKey(String name, String url) {
        return (name != null ? name.trim().toLowerCase() : "")
                + "|||" + (url != null ? url.trim().toLowerCase() : "");
    }

    /** JSON 导入结果 */
    public static class ImportResult {
        public final int success;
        public final int skipped;
        public final String error;

        public ImportResult(int success, int skipped, String error) {
            this.success = success;
            this.skipped = skipped;
            this.error = error;
        }
    }

    private List<CrawlRule> getCurrentRules() {
        List<CrawlRule> rules = rulesLiveData.getValue();
        return rules != null ? new ArrayList<>(rules) : new ArrayList<>();
    }
}
