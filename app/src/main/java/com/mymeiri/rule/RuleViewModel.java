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
        resolveInheritance(rules);
        rulesLiveData.setValue(rules);
    }

    /**
     * 解析规则继承：将每条规则的 extendsRuleName 解析为字段级继承
     * 子规则中 null 或空的字段从父规则复制
     * 支持链式继承（自动解析，循环引用时停止）
     */
    private void resolveInheritance(List<CrawlRule> rules) {
        // 构建 name → CrawlRule 索引
        java.util.Map<String, CrawlRule> nameIndex = new java.util.HashMap<>();
        for (CrawlRule r : rules) {
            if (r.getName() != null && !r.getName().isEmpty()) {
                if (!nameIndex.containsKey(r.getName())) {
                    nameIndex.put(r.getName(), r);
                }
            }
        }

        // 遍历每条规则，解析继承
        for (CrawlRule child : rules) {
            String parentName = child.getExtendsRuleName();
            if (parentName == null || parentName.isEmpty()) continue;

            // 防止循环继承：记录已访问的规则名
            java.util.Set<String> visited = new java.util.HashSet<>();
            visited.add(child.getName());

            CrawlRule current = child;
            while (parentName != null && !parentName.isEmpty()) {
                CrawlRule parent = nameIndex.get(parentName);
                if (parent == null) break; // 父规则不存在
                if (visited.contains(parentName)) break; // 检测到循环

                visited.add(parentName);

                // 将父规则的非空字段复制到当前规则（仅复制 null/空的字段）
                inheritFields(current, parent);
                current = parent;
                parentName = parent.getExtendsRuleName();
            }
        }
    }

    /** 将父规则的字段值复制到子规则（子规则为 null/空时才复制） */
    private void inheritFields(CrawlRule child, CrawlRule parent) {
        if (child.getUrl() == null || child.getUrl().isEmpty())
            child.setUrl(parent.getUrl());
        if (child.getItemSelector() == null || child.getItemSelector().isEmpty())
            child.setItemSelector(parent.getItemSelector());
        if (child.getTitleSelector() == null || child.getTitleSelector().isEmpty())
            child.setTitleSelector(parent.getTitleSelector());
        if (child.getLinkSelector() == null || child.getLinkSelector().isEmpty())
            child.setLinkSelector(parent.getLinkSelector());
        if (child.getImageSelector() == null || child.getImageSelector().isEmpty())
            child.setImageSelector(parent.getImageSelector());
        if (child.getTimeSelector() == null || child.getTimeSelector().isEmpty())
            child.setTimeSelector(parent.getTimeSelector());
        if (child.getSummarySelector() == null || child.getSummarySelector().isEmpty())
            child.setSummarySelector(parent.getSummarySelector());
        if (child.getTargetTab() == null || child.getTargetTab().isEmpty())
            child.setTargetTab(parent.getTargetTab());
        if (child.getSelectorType() == null || child.getSelectorType().isEmpty())
            child.setSelectorType(parent.getSelectorType());
        if (child.getHeaders() == null || child.getHeaders().isEmpty())
            child.setHeaders(parent.getHeaders());
        if (child.getContentJsonArrayPath() == null || child.getContentJsonArrayPath().isEmpty())
            child.setContentJsonArrayPath(parent.getContentJsonArrayPath());
        if (child.getDetailContentSelector() == null || child.getDetailContentSelector().isEmpty())
            child.setDetailContentSelector(parent.getDetailContentSelector());
        if (child.getDetailTitleSelector() == null || child.getDetailTitleSelector().isEmpty())
            child.setDetailTitleSelector(parent.getDetailTitleSelector());
        if (child.getDetailTimeSelector() == null || child.getDetailTimeSelector().isEmpty())
            child.setDetailTimeSelector(parent.getDetailTimeSelector());
        if (child.getDetailImageSelector() == null || child.getDetailImageSelector().isEmpty())
            child.setDetailImageSelector(parent.getDetailImageSelector());
        if (child.getDetailVideoSelector() == null || child.getDetailVideoSelector().isEmpty())
            child.setDetailVideoSelector(parent.getDetailVideoSelector());
        if (child.getDetailSelectorType() == null || child.getDetailSelectorType().isEmpty())
            child.setDetailSelectorType(parent.getDetailSelectorType());
        if (child.getDetailFilterSelectors() == null || child.getDetailFilterSelectors().isEmpty())
            child.setDetailFilterSelectors(parent.getDetailFilterSelectors());
        if (child.getExtractStartDelimiter() == null || child.getExtractStartDelimiter().isEmpty())
            child.setExtractStartDelimiter(parent.getExtractStartDelimiter());
        if (child.getExtractEndDelimiter() == null || child.getExtractEndDelimiter().isEmpty())
            child.setExtractEndDelimiter(parent.getExtractEndDelimiter());
        if (child.getSearchParamName() == null || child.getSearchParamName().isEmpty())
            child.setSearchParamName(parent.getSearchParamName());
        if (child.getUserAgents() == null || child.getUserAgents().isEmpty())
            child.setUserAgents(parent.getUserAgents());
        if (child.getPaginationParamName() == null || child.getPaginationParamName().isEmpty())
            child.setPaginationParamName(parent.getPaginationParamName());

        // boolean/int/long 字段：子规则为默认值时继承
        if (!child.isContentIsJson()) child.setContentIsJson(parent.isContentIsJson());
        if (!child.isSearchEnabled()) child.setSearchEnabled(parent.isSearchEnabled());
        if (!child.isExtractEnabled()) child.setExtractEnabled(parent.isExtractEnabled());
        if (!child.isWbiSignEnabled()) child.setWbiSignEnabled(parent.isWbiSignEnabled());
        if (!child.isDetailExtractEnabled()) child.setDetailExtractEnabled(parent.isDetailExtractEnabled());
        if (!child.isPaginationEnabled()) child.setPaginationEnabled(parent.isPaginationEnabled());
        if (child.getRequestDelay() == 0) child.setRequestDelay(parent.getRequestDelay());
        if (child.getMaxResults() == 0) child.setMaxResults(parent.getMaxResults());
        if (child.getPaginationMaxPages() == 0) child.setPaginationMaxPages(parent.getPaginationMaxPages());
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

        // 构建已存在规则的 name 集合（用于检查继承引用）
        java.util.Set<String> existingNames = new java.util.HashSet<>();
        for (CrawlRule r : rules) {
            if (r.getName() != null) existingNames.add(r.getName());
        }

        int success = 0;
        int skipped = 0;
        java.util.List<String> warnings = new java.util.ArrayList<>();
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

            // 检查继承引用：父规则不在已存在集合中也不在本次导入集合中
            if (rule.getExtendsRuleName() != null && !rule.getExtendsRuleName().isEmpty()) {
                if (!existingNames.contains(rule.getExtendsRuleName())) {
                    boolean foundInImport = false;
                    for (CrawlRule r : imported) {
                        if (rule.getExtendsRuleName().equals(r.getName())) {
                            foundInImport = true;
                            break;
                        }
                    }
                    if (!foundInImport) {
                        existingNames.add(rule.getExtendsRuleName()); // 避免重复警告
                        warnings.add("规则「" + rule.getName() + "」继承的父规则「"
                                + rule.getExtendsRuleName() + "」不存在，继承将无法生效");
                    }
                }
            }
        }

        if (success > 0) {
            saveRules(rules);
        }

        return new ImportResult(success, skipped, null, warnings);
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
        public final java.util.List<String> warnings;

        public ImportResult(int success, int skipped, String error) {
            this(success, skipped, error, new java.util.ArrayList<String>());
        }

        public ImportResult(int success, int skipped, String error, java.util.List<String> warnings) {
            this.success = success;
            this.skipped = skipped;
            this.error = error;
            this.warnings = warnings != null ? warnings : new java.util.ArrayList<String>();
        }

        public boolean hasWarnings() { return !warnings.isEmpty(); }
    }

    private List<CrawlRule> getCurrentRules() {
        List<CrawlRule> rules = rulesLiveData.getValue();
        return rules != null ? new ArrayList<>(rules) : new ArrayList<>();
    }
}
