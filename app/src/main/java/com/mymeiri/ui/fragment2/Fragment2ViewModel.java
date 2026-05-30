package com.mymeiri.ui.fragment2;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

/**
 * Tab2 的 ViewModel - 当前仅提供占位文本
 * 后续可扩展为管理 Tab2 的实际业务数据
 */
public class Fragment2ViewModel extends ViewModel {

    /** 占位文本数据 */
    private final MutableLiveData<String> mText;

    public Fragment2ViewModel() {
        mText = new MutableLiveData<>();
        // 设置默认占位文本
        mText.setValue("This is Fragment2 fragment");
    }

    /** 返回显示的文本 */
    public LiveData<String> getText() {
        return mText;
    }
}
