package com.mymeiri.ui.fragment1;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import java.util.ArrayList;
import java.util.List;

/**
 * ViewPager2 适配器 - 支持动态添加/移除页面
 * 不传递新闻数据给 PageFragment，改为由 PageFragment 从 ViewModel 获取
 */
public class PageAdapter extends FragmentStateAdapter {

    /** 页面数据列表：每个元素代表一个标签页 */
    private final List<Fragment1ViewModel.PageItem> pages = new ArrayList<>();

    public PageAdapter(@NonNull FragmentActivity fragmentActivity) {
        super(fragmentActivity);
    }

    public PageAdapter(@NonNull Fragment fragment) {
        super(fragment);
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
        Fragment1ViewModel.PageItem item = pages.get(position);
        return PageFragment.newInstance(position, item.getTitle());
    }

    @Override
    public int getItemCount() {
        return pages.size();
    }

    /** 获取页面标题（用于 TabLayout） */
    public String getPageTitle(int position) {
        return pages.get(position).getTitle();
    }

    /** 从 ViewModel 数据同步页面列表 */
    public void syncData(List<Fragment1ViewModel.PageItem> newPages) {
        pages.clear();
        pages.addAll(newPages);
        notifyDataSetChanged();
    }

    /** 动态添加页面 */
    public void addPage(Fragment1ViewModel.PageItem page) {
        pages.add(page);
        notifyItemInserted(pages.size() - 1);
    }

    /** 在指定位置插入页面 */
    public void addPage(int position, Fragment1ViewModel.PageItem page) {
        pages.add(position, page);
        notifyItemInserted(position);
    }

    /** 移除指定位置的页面 */
    public void removePage(int position) {
        if (position >= 0 && position < pages.size()) {
            pages.remove(position);
            notifyItemRemoved(position);
        }
    }

    /** 移除所有页面 */
    public void clearAll() {
        int size = pages.size();
        pages.clear();
        notifyItemRangeRemoved(0, size);
    }

    // ========== 稳定 ID（防止删除中间 Tab 后 Fragment 错位） ==========

    @Override
    public long getItemId(int position) {
        // 用标题 hash 作为稳定 ID，删除中间项后 fragment 不会被错误复用到其他位置
        return pages.get(position).getTitle().hashCode();
    }

    @Override
    public boolean containsItem(long itemId) {
        for (Fragment1ViewModel.PageItem page : pages) {
            if (page.getTitle().hashCode() == itemId) return true;
        }
        return false;
    }
}
