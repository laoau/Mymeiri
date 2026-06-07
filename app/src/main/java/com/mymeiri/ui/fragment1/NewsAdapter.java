package com.mymeiri.ui.fragment1;

import android.content.Context;
import android.text.Html;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.mymeiri.R;
import com.mymeiri.service.MediaPlaybackService;
import com.mymeiri.util.ContentTypeUtil;

import java.util.List;

/**
 * 新闻列表适配器 - RecyclerView 适配器
 * 每项展示：标题、时间、摘要、图片（异步加载）
 * 点击跳转 NewsDetailActivity 用 WebView 打开详情页
 */
public class NewsAdapter extends RecyclerView.Adapter<NewsAdapter.ViewHolder> {

    /** 新闻数据列表 */
    private List<NewsItem> data;
    /** 上下文（用于启动 Activity） */
    private Context context;
    /** 点击事件监听器 */
    private OnItemClickListener onItemClickListener;
    /** 当前正在播放的条目 detailUrl（用于列表高亮） */
    private String playingPageUrl;

    public interface OnItemClickListener {
        /** 点击某条新闻 */
        void onItemClick(NewsItem item, int position);
    }

    /** 设置点击监听器 */
    public void setOnItemClickListener(OnItemClickListener listener) {
        this.onItemClickListener = listener;
    }

    /** 设置当前正在播放的条目 URL，刷新列表更新高亮 */
    public void setPlayingPageUrl(String url) {
        this.playingPageUrl = url;
        notifyDataSetChanged();
    }

    public NewsAdapter(Context context, List<NewsItem> data) {
        this.context = context;
        this.data = data;
    }

    /**
     * 替换全部数据并刷新列表
     */
    public void setData(List<NewsItem> newData) {
        this.data = newData;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_news, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        NewsItem item = data.get(position);
        // B站搜索结果的标题含有 <em class="keyword"> 标签，需要去除HTML
        String title = item.getTitle();
        if (title != null && title.contains("<") && title.contains(">")) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                title = Html.fromHtml(title, Html.FROM_HTML_MODE_COMPACT).toString();
            } else {
                title = Html.fromHtml(title).toString();
            }
        }
        holder.tvTitle.setText(title);
        holder.tvTime.setText(item.getTime());
        holder.tvSummary.setText(item.getSummary());

        // 加载图片（Glide 带缓存、缩放、占位图）
        Glide.with(holder.ivImage.getContext())
                .load(item.getImageUrl())
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .centerCrop()
                .into(holder.ivImage);

        // 高亮当前播放的条目：显示左侧绿色指示条
        String detailUrl = item.getDetailUrl();
        boolean isPlaying = detailUrl != null && detailUrl.equals(playingPageUrl);
        holder.playingIndicator.setVisibility(isPlaying ? View.VISIBLE : View.GONE);

        // 点击跳转：用 ContentTypeUtil 智能识别链接类型
        // 流媒体 → AudioPlayerActivity（ExoPlayer 播放音视频）
        // 普通网页 → NewsDetailActivity（WebView 加载）
        holder.itemView.setOnClickListener(v -> {
            if (detailUrl == null || detailUrl.isEmpty()) return;
            ContentTypeUtil.openUrl(context, item);
        });
    }

    @Override
    public int getItemCount() {
        return data == null ? 0 : data.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        /** 新闻图片 */
        ImageView ivImage;
        /** 新闻标题 */
        TextView tvTitle;
        /** 发布时间 */
        TextView tvTime;
        /** 内容摘要 */
        TextView tvSummary;
        /** 播放中指示条 */
        View playingIndicator;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivImage = itemView.findViewById(R.id.iv_news_image);
            tvTitle = itemView.findViewById(R.id.tv_news_title);
            tvTime = itemView.findViewById(R.id.tv_news_time);
            tvSummary = itemView.findViewById(R.id.tv_news_summary);
            playingIndicator = itemView.findViewById(R.id.view_playing_indicator);
        }
    }
}
