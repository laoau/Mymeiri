package com.mymeiri.ui.fragment3;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.mymeiri.R;
import com.mymeiri.util.AppLogger;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 日志查看弹窗 - BottomSheetDialogFragment
 * 展示 AppLogger 记录的应用运行日志
 * 支持搜索、刷新、清空、统计
 */
public class LogViewDialog extends BottomSheetDialogFragment {

    private RecyclerView rvLogEntries;
    private TextView tvEmpty;
    private TextView tvLogCount;
    private TextView tvLogStatsError;
    private TextView tvLogStatsWarn;
    private TextView tvLogStatsInfo;
    private TextView tvLogRefresh;
    private TextView btnClearLogs;
    private TextView btnCopyLogs;
    private EditText etSearch;

    private LogAdapter adapter;
    private List<Map<String, Object>> allLogs = new ArrayList<>();
    private List<Map<String, Object>> filteredLogs = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.dialog_log_view, container, false);

        rvLogEntries = view.findViewById(R.id.rv_log_entries);
        tvEmpty = view.findViewById(R.id.tv_log_empty);
        tvLogCount = view.findViewById(R.id.tv_log_count);
        tvLogStatsError = view.findViewById(R.id.tv_log_stats_error);
        tvLogStatsWarn = view.findViewById(R.id.tv_log_stats_warn);
        tvLogStatsInfo = view.findViewById(R.id.tv_log_stats_info);
        tvLogRefresh = view.findViewById(R.id.tv_log_refresh);
        btnClearLogs = view.findViewById(R.id.btn_clear_logs);
        etSearch = view.findViewById(R.id.et_log_search);

        rvLogEntries.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new LogAdapter(filteredLogs);
        rvLogEntries.setAdapter(adapter);

        loadLogs();

        // 搜索
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterLogs(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // 刷新
        tvLogRefresh.setOnClickListener(v -> loadLogs());

        // 清空
        btnClearLogs.setOnClickListener(v -> {
            new AlertDialog.Builder(requireContext())
                    .setTitle("清空日志")
                    .setMessage("确定要清空所有日志记录吗？")
                    .setPositiveButton("清空", (dialog, which) -> {
                        AppLogger.clearLogs();
                        AppLogger.clearUnreadErrors();
                        loadLogs();
                    })
                    .setNegativeButton("取消", null)
                    .show();
        });

        // 复制日志按钮
        ViewGroup parent = (ViewGroup) btnClearLogs.getParent();
        btnCopyLogs = new TextView(requireContext());
        btnCopyLogs.setText("复制");
        btnCopyLogs.setTextSize(14);
        btnCopyLogs.setPadding(24, 12, 24, 12);
        btnCopyLogs.setTextColor(requireContext().getColor(R.color.primary));
        btnCopyLogs.setOnClickListener(v -> copyAllLogs());
        // 插入到清空按钮旁边
        int clearIndex = parent.indexOfChild(btnClearLogs);
        parent.addView(btnCopyLogs, clearIndex);

        return view;
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        AppLogger.clearUnreadErrors();
    }

    /**
     * 加载并显示日志
     */
    private void loadLogs() {
        allLogs = AppLogger.readLogs();
        filterLogs(etSearch.getText().toString());
        updateStats();
    }

    /**
     * 根据搜索关键词过滤日志
     */
    private void filterLogs(String query) {
        filteredLogs.clear();
        if (query.isEmpty()) {
            filteredLogs.addAll(allLogs);
        } else {
            String lower = query.toLowerCase(Locale.getDefault());
            for (Map<String, Object> entry : allLogs) {
                String msg = entry.containsKey("msg") ? String.valueOf(entry.get("msg")) : "";
                String tag = entry.containsKey("tag") ? String.valueOf(entry.get("tag")) : "";
                String level = entry.containsKey("level") ? String.valueOf(entry.get("level")) : "";
                if (msg.toLowerCase(Locale.getDefault()).contains(lower)
                        || tag.toLowerCase(Locale.getDefault()).contains(lower)
                        || level.toLowerCase(Locale.getDefault()).contains(lower)) {
                    filteredLogs.add(entry);
                }
            }
        }

        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }

        tvEmpty.setVisibility(filteredLogs.isEmpty() ? View.VISIBLE : View.GONE);
        rvLogEntries.setVisibility(filteredLogs.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /**
     * 更新统计信息
     */
    private void updateStats() {
        int errorCount = 0;
        int warnCount = 0;
        int infoCount = 0;

        for (Map<String, Object> entry : allLogs) {
            String level = entry.containsKey("level") ? String.valueOf(entry.get("level")) : "";
            switch (level) {
                case "ERROR":
                    errorCount++;
                    break;
                case "WARN":
                    warnCount++;
                    break;
                default:
                    infoCount++;
                    break;
            }
        }

        tvLogCount.setText("共 " + allLogs.size() + " 条");
        tvLogStatsError.setText("错误: " + errorCount);
        tvLogStatsWarn.setText("警告: " + warnCount);
        tvLogStatsInfo.setText("信息: " + infoCount);
    }

    /**
     * 复制全部日志到剪贴板
     */
    private void copyAllLogs() {
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> entry : allLogs) {
            String level = entry.containsKey("level") ? String.valueOf(entry.get("level")) : "";
            String tag = entry.containsKey("tag") ? String.valueOf(entry.get("tag")) : "";
            String msg = entry.containsKey("msg") ? String.valueOf(entry.get("msg")) : "";
            String time = entry.containsKey("time") ? String.valueOf(entry.get("time")) : "";
            sb.append("[").append(level).append("] ")
                    .append(time).append(" ")
                    .append(tag).append(": ")
                    .append(msg).append("\n");
        }

        ClipboardManager cm = (ClipboardManager) requireContext()
                .getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            ClipData clip = ClipData.newPlainText("app_logs", sb.toString());
            cm.setPrimaryClip(clip);
            Toast.makeText(getContext(), "已复制 " + allLogs.size() + " 条日志", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * 日志列表适配器
     */
    private static class LogAdapter extends RecyclerView.Adapter<LogAdapter.ViewHolder> {

        private final List<Map<String, Object>> logs;
        private final SimpleDateFormat parseFormat =
                new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault());
        private final SimpleDateFormat displayFormat =
                new SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault());

        LogAdapter(List<Map<String, Object>> logs) {
            this.logs = logs;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_log_entry, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Map<String, Object> entry = logs.get(position);

            String level = entry.containsKey("level") ? String.valueOf(entry.get("level")) : "";
            String tag = entry.containsKey("tag") ? String.valueOf(entry.get("tag")) : "";
            String msg = entry.containsKey("msg") ? String.valueOf(entry.get("msg")) : "";
            String time = entry.containsKey("time") ? String.valueOf(entry.get("time")) : "";
            String stack = entry.containsKey("stack") ? String.valueOf(entry.get("stack")) : null;

            // 格式化时间
            String displayTime = time;
            try {
                Date date = parseFormat.parse(time);
                if (date != null) {
                    displayTime = displayFormat.format(date);
                }
            } catch (Exception e) {
                Log.w("LogAdapter", "时间格式化失败", e);
            }

            holder.tvTime.setText(displayTime);
            holder.tvTag.setText(tag);
            holder.tvMessage.setText(msg);

            // 根据级别设置颜色
            switch (level) {
                case "ERROR":
                    holder.vLevelIndicator.setBackgroundColor(
                            holder.itemView.getContext().getColor(R.color.error));
                    holder.tvTag.setTextColor(
                            holder.itemView.getContext().getColor(R.color.error));
                    break;
                case "WARN":
                    holder.vLevelIndicator.setBackgroundColor(0xFFFF8D00);
                    holder.tvTag.setTextColor(0xFFFF8D00);
                    break;
                default:
                    holder.vLevelIndicator.setBackgroundColor(
                            holder.itemView.getContext().getColor(R.color.primary));
                    holder.tvTag.setTextColor(
                            holder.itemView.getContext().getColor(R.color.nav_unselected));
                    break;
            }

            // 是否有展开的堆栈
            boolean hasStack = stack != null && !stack.isEmpty();
            holder.tvStack.setVisibility(hasStack ? View.VISIBLE : View.GONE);
            if (hasStack) {
                holder.tvStack.setText(stack);
            }

            // 点击展开/收起堆栈
            holder.itemView.setOnClickListener(v -> {
                if (hasStack) {
                    if (holder.tvStack.getVisibility() == View.VISIBLE) {
                        holder.tvStack.setVisibility(View.GONE);
                    } else {
                        holder.tvStack.setVisibility(View.VISIBLE);
                    }
                }
            });

            // 长按复制单条日志
            holder.itemView.setOnLongClickListener(v -> {
                StringBuilder sb = new StringBuilder();
                sb.append("[").append(level).append("] ")
                  .append(time).append(" ")
                  .append(tag).append(": ")
                  .append(msg);
                if (stack != null && !stack.isEmpty()) {
                    sb.append("\n").append(stack);
                }
                ClipboardManager cm = (ClipboardManager) holder.itemView.getContext()
                        .getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("log_entry", sb.toString()));
                    Toast.makeText(holder.itemView.getContext(),
                            "已复制该条日志", Toast.LENGTH_SHORT).show();
                }
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return logs.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final View vLevelIndicator;
            final TextView tvTime;
            final TextView tvTag;
            final TextView tvMessage;
            final TextView tvStack;

            ViewHolder(View itemView) {
                super(itemView);
                vLevelIndicator = itemView.findViewById(R.id.v_level_indicator);
                tvTime = itemView.findViewById(R.id.tv_log_time);
                tvTag = itemView.findViewById(R.id.tv_log_tag);
                tvMessage = itemView.findViewById(R.id.tv_log_message);
                tvStack = itemView.findViewById(R.id.tv_log_stack);
            }
        }
    }
}
