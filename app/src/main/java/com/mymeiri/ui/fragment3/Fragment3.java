package com.mymeiri.ui.fragment3;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

import com.mymeiri.R;
import com.mymeiri.rule.CrawlRuleListActivity;

/**
 * Tab3 页面 - 功能入口页
 * 当前提供"爬虫规则管理"的跳转入口
 * 点击 card_crawl_rules 卡片跳转到 CrawlRuleListActivity
 */
public class Fragment3 extends Fragment {

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_fragment3, container, false);

        // 点击爬虫规则卡片 -> 跳转到规则管理页面
        CardView cardCrawlRules = root.findViewById(R.id.card_crawl_rules);
        cardCrawlRules.setOnClickListener(v -> {
            Intent intent = new Intent(getActivity(), CrawlRuleListActivity.class);
            startActivity(intent);
        });

        return root;
    }
}
