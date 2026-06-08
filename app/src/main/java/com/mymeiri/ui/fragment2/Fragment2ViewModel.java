package com.mymeiri.ui.fragment2;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.List;

/**
 * 书签链接 ViewModel
 * 管理手动添加的链接列表数据
 */
public class Fragment2ViewModel extends ViewModel {

    private final MutableLiveData<List<LinkItem>> linkList = new MutableLiveData<>(new ArrayList<>());

    public LiveData<List<LinkItem>> getLinkList() {
        return linkList;
    }

    public void addLink(LinkItem item) {
        List<LinkItem> list = linkList.getValue();
        if (list != null) {
            list.add(item);
            linkList.setValue(new ArrayList<>(list));
        }
    }

    public void addAll(List<LinkItem> items) {
        List<LinkItem> list = linkList.getValue();
        if (list != null && items != null && !items.isEmpty()) {
            list.addAll(items);
            linkList.setValue(new ArrayList<>(list));
        }
    }

    public void removeLink(int position) {
        List<LinkItem> list = linkList.getValue();
        if (list != null && position >= 0 && position < list.size()) {
            list.remove(position);
            linkList.setValue(new ArrayList<>(list));
        }
    }

    public void replaceAll(List<LinkItem> newList) {
        linkList.setValue(new ArrayList<>(newList));
    }

    public void clearAll() {
        linkList.setValue(new ArrayList<>());
    }
}
