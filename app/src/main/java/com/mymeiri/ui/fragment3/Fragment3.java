package com.mymeiri.ui.fragment3;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

import com.mymeiri.R;
import com.mymeiri.rule.CrawlRuleListActivity;
import com.mymeiri.util.AppLogger;

/**
 * Tab3 页面 - 设置与功能入口页
 * 提供"爬虫规则管理"和"日志记录"两个功能入口
 */
public class Fragment3 extends Fragment {

    private TextView tvLogSummary;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_fragment3, container, false);

        // 爬虫规则管理卡片
        CardView cardCrawlRules = root.findViewById(R.id.card_crawl_rules);
        cardCrawlRules.setOnClickListener(v -> {
            Intent intent = new Intent(getActivity(), CrawlRuleListActivity.class);
            startActivity(intent);
        });

        // 日志管理卡片
        tvLogSummary = root.findViewById(R.id.tv_log_summary);
        CardView cardLogView = root.findViewById(R.id.card_log_view);
        cardLogView.setOnClickListener(v -> {
            LogViewDialog dialog = new LogViewDialog();
            dialog.show(getParentFragmentManager(), "LogViewDialog");
        });

        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        updateLogSummary();
    }

    /**
     * 更新日志摘要信息
     */
    private void updateLogSummary() {
        if (tvLogSummary == null) return;
        int count = AppLogger.getLogCount();
        if (count > 0) {
            long sizeBytes = AppLogger.getLogFileSize();
            String sizeStr;
            if (sizeBytes < 1024) {
                sizeStr = sizeBytes + "B";
            } else if (sizeBytes < 1024 * 1024) {
                sizeStr = String.format("%.1fKB", sizeBytes / 1024.0);
            } else {
                sizeStr = String.format("%.1fMB", sizeBytes / (1024.0 * 1024.0));
            }
            tvLogSummary.setText("共 " + count + " 条记录，" + sizeStr);
        } else {
            tvLogSummary.setText("查看应用运行日志");
        }
    }
}
