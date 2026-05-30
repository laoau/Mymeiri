package com.mymeiri.ui.fragment1;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 首页 ViewModel - 管理多标签页数据的增删改
 * 每个 PageItem 代表一个标签页（标题 + 新闻列表）
 * 数据更改通过 LiveData 通知 Fragment1 刷新 UI
 */
public class Fragment1ViewModel extends ViewModel {

    /** 页面列表 LiveData，驱动 UI 更新 */
    private final MutableLiveData<List<PageItem>> pageList = new MutableLiveData<>(new ArrayList<>());

    public LiveData<List<PageItem>> getPageList() {
        return pageList;
    }

    /**
     * 添加一个新闻列表页面
     */
    public void addPage(String title, List<NewsItem> newsList) {
        List<PageItem> list = pageList.getValue();
        if (list != null) {
            list.add(new PageItem(title, newsList));
            pageList.setValue(new ArrayList<>(list));
        }
    }

    /**
     * 在指定位置插入新闻列表页面
     */
    public void addPage(int position, String title, List<NewsItem> newsList) {
        List<PageItem> list = pageList.getValue();
        if (list != null && position >= 0 && position <= list.size()) {
            list.add(position, new PageItem(title, newsList));
            pageList.setValue(new ArrayList<>(list));
        }
    }

    /**
     * 根据标题增量合并新闻数据（URL 去重，新条目插入到前面）
     * 用于自动爬取结果回填，不依赖 position
     */
    public void mergePageDataByTitle(String title, List<NewsItem> newItems) {
        List<PageItem> list = pageList.getValue();
        if (list == null) return;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getTitle().equals(title)) {
                List<NewsItem> merged = mergeWithDedup(list.get(i).getNewsList(), newItems);
                list.set(i, new PageItem(title, merged));
                pageList.setValue(new ArrayList<>(list));
                return;
            }
        }
    }

    /**
     * 更新指定位置的页面数据（增量合并 + URL 去重，用于下拉刷新）
     */
    public void mergePageData(int position, List<NewsItem> newItems) {
        List<PageItem> list = pageList.getValue();
        if (list == null || position < 0 || position >= list.size()) return;
        List<NewsItem> merged = mergeWithDedup(list.get(position).getNewsList(), newItems);
        list.set(position, new PageItem(list.get(position).getTitle(), merged));
        pageList.setValue(new ArrayList<>(list));
    }

    /**
     * 合并新旧数据：新条目去重后插到前面，保留旧条目
     * 以 detailUrl 为唯一标识去重
     */
    private List<NewsItem> mergeWithDedup(List<NewsItem> existing, List<NewsItem> incoming) {
        // 收集现有 URL
        Set<String> existingUrls = new HashSet<>();
        for (NewsItem item : existing) {
            if (item.getDetailUrl() != null) {
                existingUrls.add(item.getDetailUrl());
            }
        }
        // 筛选出新条目（URL 不在现有集合中）
        List<NewsItem> result = new ArrayList<>();
        for (NewsItem item : incoming) {
            if (item.getDetailUrl() != null && !existingUrls.contains(item.getDetailUrl())) {
                result.add(item);
                existingUrls.add(item.getDetailUrl());
            }
        }
        // 新条目在前，旧条目在后
        result.addAll(existing);
        return result;
    }

    /**
     * 移动页面位置（用于 Tab 排序调整）
     * @param fromPosition 原位置
     * @param toPosition 目标位置
     */
    public void movePage(int fromPosition, int toPosition) {
        List<PageItem> list = pageList.getValue();
        if (list == null || fromPosition < 0 || fromPosition >= list.size()
                || toPosition < 0 || toPosition >= list.size() || fromPosition == toPosition) {
            return;
        }
        PageItem item = list.remove(fromPosition);
        list.add(toPosition, item);
        pageList.setValue(new ArrayList<>(list));
    }

    /**
     * 移除指定位置的页面
     */
    public void removePage(int position) {
        List<PageItem> list = pageList.getValue();
        if (list != null && position >= 0 && position < list.size()) {
            list.remove(position);
            pageList.setValue(new ArrayList<>(list));
        }
    }

    /**
     * 用新列表替换全部页面数据（用于 Tab 重新排序后整体更新）
     */
    public void replaceAllPages(List<PageItem> newList) {
        pageList.setValue(new ArrayList<>(newList));
    }

    /**
     * 移除所有页面
     */
    public void clearAll() {
        pageList.setValue(new ArrayList<>());
    }

    /**
     * 页面数据单元：包含标题和该页面的新闻列表
     */
    public static class PageItem {
        private String title;
        private List<NewsItem> newsList;

        public PageItem(String title, List<NewsItem> newsList) {
            this.title = title;
            this.newsList = newsList;
        }

        public String getTitle() { return title; }
        public List<NewsItem> getNewsList() { return newsList; }
    }
}
