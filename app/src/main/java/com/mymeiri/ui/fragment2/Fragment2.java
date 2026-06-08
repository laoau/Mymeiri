package com.mymeiri.ui.fragment2;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mymeiri.AudioPlayerActivity;
import com.mymeiri.R;
import com.mymeiri.ui.fragment1.NewsItem;
import com.mymeiri.util.AppGson;
import com.mymeiri.util.AppLogger;
import com.mymeiri.util.ContentTypeUtil;
import com.mymeiri.util.NetworkClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 书签链接页面
 * 用户手动添加自定义链接（标题 + URL），支持点击打开和删除
 */
public class Fragment2 extends Fragment {

    private static final String PREFS_NAME = "bookmark_links";
    private static final String LINKS_KEY = "links_list";

    private RecyclerView recyclerView;
    private LiveAdapter adapter;
    private Fragment2ViewModel viewModel;
    private TextView tvEmptyHint;
    private List<LinkItem> linkData = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_fragment2, container, false);

        viewModel = new ViewModelProvider(this).get(Fragment2ViewModel.class);
        recyclerView = root.findViewById(R.id.rv_links);
        FloatingActionButton fabAdd = root.findViewById(R.id.fab_add);
        tvEmptyHint = root.findViewById(R.id.tv_empty_hint);

        setupRecyclerView();
        observeData();
        loadLinks();

        fabAdd.setOnClickListener(v -> showImportChoiceDialog());

        return root;
    }

    /** 弹出添加方式选择弹窗 */
    private void showImportChoiceDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle("添加链接")
                .setItems(new CharSequence[]{"手动添加", "从网络导入"},
                        (dialog, which) -> {
                            if (which == 0) showAddLinkDialog();
                            else showImportFromUrlDialog();
                        })
                .show();
    }

    private void setupRecyclerView() {
        adapter = new LiveAdapter(requireContext(), linkData);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);
        recyclerView.setPadding(
            recyclerView.getPaddingLeft(),
            recyclerView.getPaddingTop(),
            recyclerView.getPaddingRight(),
            getResources().getDimensionPixelSize(R.dimen.spacing_xl));

        adapter.setOnItemClickListener(new LiveAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(LinkItem item, int position) {
                if (item.hasMultipleUrls()) {
                    // 多源频道：直接打开播放器，传所有 URL 用于故障转移
                    android.content.Intent intent = new android.content.Intent(requireContext(), AudioPlayerActivity.class);
                    intent.putExtra("audio_url", item.getUrl());
                    intent.putExtra("audio_title", item.getTitle());
                    intent.putExtra("referer_url", item.getUrl());
                    // 将所有源的 URL 编码为 JSON 数组传过去
                    java.util.List<String> urlList = new java.util.ArrayList<>();
                    for (ChannelLink cl : item.getAllUrls()) {
                        urlList.add(cl.getUrl());
                    }
                    intent.putExtra("all_urls_json", AppGson.get().toJson(urlList));
                    startActivity(intent);
                } else {
                    // 单源：走常规流程（自动识别流媒体或网页）
                    ContentTypeUtil.openUrl(requireContext(),
                            new NewsItem(item.getTitle(), null, null, null, item.getUrl()));
                }
            }

            @Override
            public void onDeleteClick(LinkItem item, int position) {
                confirmDelete(position);
            }
        });
    }

    private void observeData() {
        viewModel.getLinkList().observe(getViewLifecycleOwner(), items -> {
            if (items == null) return;
            linkData = items;
            adapter.setData(items);
            tvEmptyHint.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    /** 从 SharedPreferences 加载保存的链接 */
    private void loadLinks() {
        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(LINKS_KEY, null);
        if (json == null) {
            tvEmptyHint.setVisibility(View.VISIBLE);
            return;
        }
        try {
            List<LinkItem> items = AppGson.get().fromJson(json,
                    new com.google.gson.reflect.TypeToken<List<LinkItem>>() {}.getType());
            if (items != null) {
                viewModel.replaceAll(items);
            }
        } catch (Exception e) {
            // JSON 解析失败，忽略
        }
    }

    /** 保存链接到 SharedPreferences */
    private void saveLinks() {
        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = AppGson.get().toJson(linkData);
        prefs.edit().putString(LINKS_KEY, json).apply();
    }

    /** 显示添加链接弹窗 */
    private void showAddLinkDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setTitle("添加链接");

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        EditText etTitle = new EditText(requireContext());
        etTitle.setHint("标题");
        layout.addView(etTitle);

        EditText etUrl = new EditText(requireContext());
        etUrl.setHint("链接 URL");
        etUrl.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        layout.addView(etUrl);

        builder.setView(layout);
        builder.setPositiveButton("添加", (dialog, which) -> {
            String title = etTitle.getText().toString().trim();
            String url = etUrl.getText().toString().trim();
            if (TextUtils.isEmpty(title) || TextUtils.isEmpty(url)) {
                Toast.makeText(getContext(), "标题和链接不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            LinkItem item = new LinkItem(title, url);
            // 检查是否已存在相同 URL
            boolean dup = false;
            for (LinkItem existing : linkData) {
                if (existing.getUrl().equals(url)) {
                    dup = true;
                    break;
                }
            }
            if (dup) {
                Toast.makeText(getContext(), "该链接已存在", Toast.LENGTH_SHORT).show();
                return;
            }
            viewModel.addLink(item);
            saveLinks();
        });
        builder.setNegativeButton("取消", null);
        builder.show();
    }

    /** 确认删除弹窗 */
    private void confirmDelete(int position) {
        if (position < 0 || position >= linkData.size()) return;
        String title = linkData.get(position).getTitle();
        new AlertDialog.Builder(requireContext())
                .setTitle("删除链接")
                .setMessage("确定要删除 \"" + title + "\" 吗？")
                .setPositiveButton("删除", (dialog, which) -> {
                    viewModel.removeLink(position);
                    saveLinks();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 显示从网络导入弹窗：输入 m3u8 URL 批量导入 */
    private void showImportFromUrlDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setTitle("从网络导入");

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        final EditText etUrl = new EditText(requireContext());
        etUrl.setHint("m3u8 文件 URL");
        etUrl.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        layout.addView(etUrl);

        TextView tvHint = new TextView(requireContext());
        tvHint.setText("支持 m3u8/m3u 格式的直播源列表\n"
                + "也支持纯文本每行一个 URL 的格式");
        tvHint.setTextSize(12);
        tvHint.setTextColor(0xFF888888);
        tvHint.setPadding(0, 8, 0, 0);
        layout.addView(tvHint);

        builder.setView(layout);
        builder.setPositiveButton("导入", (dialog, which) -> {
            String url = etUrl.getText().toString().trim();
            if (TextUtils.isEmpty(url)) {
                Toast.makeText(getContext(), "URL 不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            doImportFromUrl(url);
        });
        builder.setNegativeButton("取消", null);
        builder.show();
    }

    /** 在后台下载 URL 内容，解析 m3u8 并批量添加 */
    private void doImportFromUrl(String url) {
        Toast.makeText(getContext(), "正在下载...", Toast.LENGTH_SHORT).show();

        executor.submit(() -> {
            try {
                String content = NetworkClient.getInstance().getString(url, null);
                if (TextUtils.isEmpty(content)) {
                    postError("下载内容为空");
                    return;
                }

                // 第 1 步：解析为 {title, url} 对（仅 URL 去重）
                List<LinkTitleUrl> pairs = parseM3u8ToPairs(content);
                if (pairs.isEmpty()) {
                    postError("未解析到任何链接，请检查 URL 是否为有效的 m3u8 文件");
                    return;
                }

                // 第 2 步：按标题分组（同频道多个源合在一起）
                java.util.LinkedHashMap<String, List<LinkTitleUrl>> grouped = new java.util.LinkedHashMap<>();
                for (LinkTitleUrl p : pairs) {
                    String key = p.title != null ? p.title : "";
                    grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
                }

                // 第 3 步：去重，过滤已存在的链接
                List<LinkItem> existingItems = linkData;
                // 收集已存在的所有 URL
                Set<String> existingUrls = new HashSet<>();
                for (LinkItem item : existingItems) {
                    existingUrls.add(item.getUrl());
                    if (item.getAllUrls() != null) {
                        for (ChannelLink cl : item.getAllUrls()) {
                            existingUrls.add(cl.getUrl());
                        }
                    }
                }

                // 过滤掉已存在的频道（所有 URL 都已存在视为已导入）
                List<List<LinkTitleUrl>> newGroups = new ArrayList<>();
                for (List<LinkTitleUrl> group : grouped.values()) {
                    List<LinkTitleUrl> newGroup = new ArrayList<>();
                    for (LinkTitleUrl p : group) {
                        if (!existingUrls.contains(p.url)) {
                            newGroup.add(p);
                        }
                    }
                    if (!newGroup.isEmpty()) newGroups.add(newGroup);
                }

                if (newGroups.isEmpty()) {
                    postError("所有频道都已存在，无新增");
                    return;
                }

                // 统计总 URL 数
                int urlCount = 0;
                for (List<LinkTitleUrl> g : newGroups) urlCount += g.size();
                final int totalUrls = urlCount;

                final int totalChannelCount = grouped.size();
                final int newChannelCount = newGroups.size();

                // 回 UI 线程确认导入
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    new AlertDialog.Builder(requireContext())
                            .setTitle("导入结果")
                            .setMessage("找到 " + totalChannelCount + " 个频道\n"
                                    + "新增 " + newChannelCount + " 个频道（" + totalUrls + " 个源）\n\n"
                                    + "是否导入并测速？")
                            .setPositiveButton("导入", (d, w) -> {
                                // 开始后台测速并导入
                                doMeasureAndImport(newGroups);
                            })
                            .setNegativeButton("取消", null)
                            .show();
                });
            } catch (Exception e) {
                AppLogger.e("Fragment2", "网络导入失败", e);
                postError("下载失败: " + e.getMessage());
            }
        });
    }

    /** 后台测速并导入（并行测速） */
    private void doMeasureAndImport(List<List<LinkTitleUrl>> groups) {
        Toast.makeText(getContext(), "正在测速 0/" + groups.size() + " ...", Toast.LENGTH_SHORT).show();

        // 用线程池并行测速
        java.util.concurrent.ExecutorService speedExecutor = java.util.concurrent.Executors.newFixedThreadPool(8);
        List<java.util.concurrent.Future<List<ChannelLink>>> futures = new ArrayList<>();

        for (List<LinkTitleUrl> group : groups) {
            futures.add(speedExecutor.submit(() -> {
                List<ChannelLink> links = new ArrayList<>();
                for (LinkTitleUrl p : group) {
                    long latency = measureTcpLatency(p.url, 1500);
                    links.add(new ChannelLink(p.url, latency));
                }
                // 按延迟升序排序（最快在前）
                links.sort((a, b) -> {
                    long la = a.getLatency() >= 0 ? a.getLatency() : Long.MAX_VALUE;
                    long lb = b.getLatency() >= 0 ? b.getLatency() : Long.MAX_VALUE;
                    return Long.compare(la, lb);
                });
                return links;
            }));
        }
        speedExecutor.shutdown();

        executor.submit(() -> {
            List<LinkItem> imported = new ArrayList<>();
            int done = 0;

            for (int i = 0; i < futures.size(); i++) {
                String channelName = groups.get(i).get(0).title;
                try {
                    List<ChannelLink> channelLinks = futures.get(i).get(5000, java.util.concurrent.TimeUnit.MILLISECONDS);
                    String bestUrl = channelLinks.get(0).getUrl();
                    imported.add(new LinkItem(channelName, bestUrl, channelLinks));
                } catch (Exception e) {
                    // 测速超时或失败：用第一个 URL 作为默认，延迟设为 -1
                    String fallbackUrl = groups.get(i).get(0).url;
                    List<ChannelLink> fallbackLinks = new ArrayList<>();
                    for (LinkTitleUrl p : groups.get(i)) {
                        fallbackLinks.add(new ChannelLink(p.url, -1));
                    }
                    imported.add(new LinkItem(channelName, fallbackUrl, fallbackLinks));
                }
                done++;

                if (done % 10 == 0 || done == groups.size()) {
                    final int d = done;
                    final int total = groups.size();
                    if (getActivity() != null) {
                        getActivity().runOnUiThread(() ->
                                Toast.makeText(getContext(),
                                        "正在测速 " + d + "/" + total + " ...",
                                        Toast.LENGTH_SHORT).show());
                    }
                }
            }

            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                viewModel.addAll(imported);
                saveLinks();
                Toast.makeText(getContext(),
                        "成功导入 " + imported.size() + " 个频道", Toast.LENGTH_SHORT).show();
            });
        });
    }

    /** TCP 连接测速（毫秒），失败返回 -1 */
    static long measureTcpLatency(String url, int timeoutMs) {
        try {
            java.net.URL parsed = new java.net.URL(url);
            String host = parsed.getHost();
            int port = parsed.getPort();
            if (port <= 0) port = "https".equals(parsed.getProtocol()) ? 443 : 80;

            long start = System.nanoTime();
            try (java.net.Socket socket = new java.net.Socket()) {
                socket.connect(new java.net.InetSocketAddress(host, port), timeoutMs);
                return (System.nanoTime() - start) / 1_000_000;
            }
        } catch (Exception e) {
            return -1;
        }
    }

    /** 临时结构：标题 + URL 对 */
    static class LinkTitleUrl {
        final String title;
        final String url;
        LinkTitleUrl(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    /** 解析 m3u8/m3u 文本为 {title, url} 对（仅 URL 去重，保留所有源） */
    static List<LinkTitleUrl> parseM3u8ToPairs(String content) {
        if (content == null) return Collections.emptyList();

        List<LinkTitleUrl> result = new ArrayList<>();
        Set<String> seenUrls = new HashSet<>();
        String[] lines = content.split("\\r?\\n");

        String pendingTitle = null;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#EXTM3U")) continue;

            // #EXTINF 行：提取标题，下一行是 URL
            if (trimmed.startsWith("#EXTINF:")) {
                int lastComma = trimmed.lastIndexOf(',');
                if (lastComma >= 0 && lastComma < trimmed.length() - 1) {
                    pendingTitle = trimmed.substring(lastComma + 1).trim();
                } else {
                    pendingTitle = null;
                }
                continue;
            }

            // 其他 # 开头的行跳过
            if (trimmed.startsWith("#")) continue;

            String url = null;
            String title = null;

            // 是 URL 行
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")
                    || trimmed.startsWith("rtmp://") || trimmed.startsWith("rtsp://")) {
                url = trimmed;
                title = pendingTitle != null ? pendingTitle : extractTitleFromUrl(url);
                pendingTitle = null;
            } else {
                // 尝试解析 "标题,URL" 格式
                int commaIdx = trimmed.indexOf(',');
                if (commaIdx > 0 && commaIdx < trimmed.length() - 1
                        && (trimmed.substring(commaIdx + 1).trim().startsWith("http"))) {
                    title = trimmed.substring(0, commaIdx).trim();
                    url = trimmed.substring(commaIdx + 1).trim();
                    if (title.isEmpty()) title = extractTitleFromUrl(url);
                }
            }

            if (url == null || seenUrls.contains(url)) continue;
            seenUrls.add(url);
            result.add(new LinkTitleUrl(title != null ? title : "", url));
        }

        return result;
    }

    /** 从 URL 中提取文件名作为标题 */
    private static String extractTitleFromUrl(String url) {
        // 取最后一个 / 后的内容，去掉扩展名
        int lastSlash = url.lastIndexOf('/');
        String name = lastSlash >= 0 ? url.substring(lastSlash + 1) : url;
        int dotIdx = name.lastIndexOf('.');
        if (dotIdx > 0) name = name.substring(0, dotIdx);
        // 如果文件名看起来像乱码（带query参数等），取整个 URL 为主
        if (name.isEmpty() || name.contains("?")) name = url;
        return name;
    }

    private void postError(String msg) {
        if (getActivity() == null) return;
        getActivity().runOnUiThread(() ->
                Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
