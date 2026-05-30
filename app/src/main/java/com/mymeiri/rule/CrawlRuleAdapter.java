package com.mymeiri.rule;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.mymeiri.R;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 爬虫规则列表适配器 - RecyclerView 适配器
 * 使用 ListAdapter + DiffUtil 实现高效的列表增量更新
 * 每项展示：规则名、URL、选择器类型徽章、运行状态、启用开关、操作按钮
 */
public class CrawlRuleAdapter extends ListAdapter<CrawlRule, CrawlRuleAdapter.ViewHolder> {

    /** 列表项事件回调接口 */
    private OnItemClickListener listener;

    public interface OnItemClickListener {
        /** 点击编辑规则 */
        void onEdit(CrawlRule rule, int position);
        /** 长按删除规则 */
        void onDelete(CrawlRule rule, int position);
        /** 点击运行按钮 */
        void onRun(CrawlRule rule, int position);
        /** 点击复制按钮 */
        void onCopy(CrawlRule rule, int position);
        /** 点击添加到首页 */
        void onAddToHome(CrawlRule rule, int position);
        /** 切换启用/禁用开关 */
        void onToggle(CrawlRule rule, int position, boolean enabled);
    }

    /** 设置列表项点击事件监听器 */
    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    /** 构造方法：配置 DiffUtil 比较规则，实现高效列表刷新 */
    public CrawlRuleAdapter() {
        super(new DiffUtil.ItemCallback<CrawlRule>() {
            @Override
            public boolean areItemsTheSame(@NonNull CrawlRule oldItem, @NonNull CrawlRule newItem) {
                return oldItem.getId() == newItem.getId();
            }

            @Override
            public boolean areContentsTheSame(@NonNull CrawlRule oldItem, @NonNull CrawlRule newItem) {
                return oldItem.getName().equals(newItem.getName())
                        && oldItem.getUrl().equals(newItem.getUrl())
                        && oldItem.isEnabled() == newItem.isEnabled()
                        && oldItem.getRunCount() == newItem.getRunCount()
                        && oldItem.getLastRunTime() == newItem.getLastRunTime()
                        && java.util.Objects.equals(oldItem.getLastRunSummary(), newItem.getLastRunSummary());
            }
        });
    }

    /** 创建 ViewHolder，加载 item_rule.xml 布局 */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_rule, parent, false);
        return new ViewHolder(view);
    }

    /** 绑定数据到 ViewHolder */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CrawlRule rule = getItem(position);
        holder.bind(rule, position, listener);
    }

    /**
     * ViewHolder - 单条规则的列表项视图
     * 包含：规则名称、URL、选择器类型徽章、运行信息、目标 Tab、状态灯、开关、操作按钮
     */
    static class ViewHolder extends RecyclerView.ViewHolder {
        /** 规则名称 */
        final TextView tvName;
        /** 规则 URL */
        final TextView tvUrl;
        /** 运行信息（次数、时间、结果） */
        final TextView tvInfo;
        /** 目标 Tab 名称 */
        final TextView tvTargetTab;
        /** 选择器类型徽章（CSS / XPath） */
        final TextView badgeSelectorType;
        /** 状态指示灯（成功绿色/失败红色） */
        final View viewStatusDot;
        /** 启用/禁用开关 */
        final SwitchCompat swEnabled;
        /** 运行按钮、复制按钮、添加首页按钮 */
        final View btnRun, btnCopy, btnAddHome;
        /** 日期格式化器（用于显示上次运行时间） */
        final SimpleDateFormat sdf = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tv_rule_name);
            tvUrl = itemView.findViewById(R.id.tv_rule_url);
            tvInfo = itemView.findViewById(R.id.tv_rule_info);
            tvTargetTab = itemView.findViewById(R.id.tv_target_tab);
            badgeSelectorType = itemView.findViewById(R.id.badge_selector_type);
            viewStatusDot = itemView.findViewById(R.id.view_status_dot);
            swEnabled = itemView.findViewById(R.id.sw_rule_enabled);
            btnRun = itemView.findViewById(R.id.btn_rule_run);
            btnCopy = itemView.findViewById(R.id.btn_rule_copy);
            btnAddHome = itemView.findViewById(R.id.btn_rule_add_home);
        }

        /** 绑定规则数据到视图 */
        void bind(CrawlRule rule, int position, OnItemClickListener listener) {
            // 规则名称和 URL
            tvName.setText(rule.getName());
            tvUrl.setText(rule.getUrl());

            // 选择器类型徽章：CSS / XPath / JSON
            String st = rule.getSelectorType();
            String type;
            if ("json".equals(st)) {
                type = "JSON";
            } else if ("xpath".equals(st)) {
                type = "XPath";
            } else {
                type = "CSS";
            }
            badgeSelectorType.setText(type);

            // 运行信息：运行次数 + 上次运行时间 + 结果摘要
            StringBuilder info = new StringBuilder();
            if (rule.getRunCount() > 0) {
                info.append("运行 ").append(rule.getRunCount()).append(" 次 · ");
            }
            if (rule.getLastRunTime() > 0) {
                info.append("上次: ").append(sdf.format(new Date(rule.getLastRunTime())));
                if (rule.getLastRunSummary() != null) {
                    info.append(" · ").append(rule.getLastRunSummary());
                }
            } else {
                info.append(itemView.getContext().getString(R.string.rule_never_run));
            }
            tvInfo.setText(info.toString());

            // 目标 Tab 标签
            if (rule.getTargetTab() != null && !rule.getTargetTab().isEmpty()) {
                tvTargetTab.setVisibility(View.VISIBLE);
                tvTargetTab.setText("Tab: " + rule.getTargetTab());
            } else {
                tvTargetTab.setVisibility(View.GONE);
            }

            // 状态指示灯：根据上次运行结果显示颜色
            //   失败 -> 红色，成功 -> 主题色，从未运行 -> 隐藏
            if (rule.getLastRunSummary() != null && rule.getLastRunSummary().contains("失败")) {
                viewStatusDot.setVisibility(View.VISIBLE);
                viewStatusDot.setBackground(itemView.getContext().getDrawable(R.drawable.bg_status_dot));
                viewStatusDot.getBackground().setTint(itemView.getContext().getColor(R.color.error));
            } else if (rule.getRunCount() > 0) {
                viewStatusDot.setVisibility(View.VISIBLE);
                viewStatusDot.setBackground(itemView.getContext().getDrawable(R.drawable.bg_status_dot));
                viewStatusDot.getBackground().setTint(itemView.getContext().getColor(R.color.primary));
            } else {
                viewStatusDot.setVisibility(View.GONE);
            }

            // Switch 开关（先清除监听避免 RecyclerView 复用导致状态错乱）
            swEnabled.setOnCheckedChangeListener(null);
            swEnabled.setChecked(rule.isEnabled());

            // 点击行 = 编辑
            itemView.setOnClickListener(v -> {
                if (listener != null) listener.onEdit(rule, position);
            });

            // 长按 = 删除
            itemView.setOnLongClickListener(v -> {
                if (listener != null) listener.onDelete(rule, position);
                return true;
            });

            // 运行按钮
            btnRun.setOnClickListener(v -> {
                if (listener != null) listener.onRun(rule, position);
            });

            // 复制按钮
            btnCopy.setOnClickListener(v -> {
                if (listener != null) listener.onCopy(rule, position);
            });

            // 添加到首页按钮
            btnAddHome.setOnClickListener(v -> {
                if (listener != null) listener.onAddToHome(rule, position);
            });

            // 启用开关切换
            swEnabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (listener != null) listener.onToggle(rule, position, isChecked);
            });
        }
    }
}
