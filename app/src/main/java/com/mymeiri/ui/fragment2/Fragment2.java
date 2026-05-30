package com.mymeiri.ui.fragment2;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.mymeiri.databinding.FragmentFragment2Binding;

/**
 * Tab2 页面 - 占位/预留页面
 * 当前仅显示一个简单文本 "This is Fragment2 fragment"
 * 后续可扩展为其他功能
 */
public class Fragment2 extends Fragment {

    private FragmentFragment2Binding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        Fragment2ViewModel fragment2ViewModel =
                new ViewModelProvider(this).get(Fragment2ViewModel.class);

        binding = FragmentFragment2Binding.inflate(inflater, container, false);
        View root = binding.getRoot();

        // 观察 ViewModel 中的文本数据并显示
        final TextView textView = binding.textFragment2;
        fragment2ViewModel.getText().observe(getViewLifecycleOwner(), textView::setText);
        return root;
    }

    /** 清理 binding 防止内存泄漏 */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
