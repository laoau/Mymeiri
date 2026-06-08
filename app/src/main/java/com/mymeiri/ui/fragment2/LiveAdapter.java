package com.mymeiri.ui.fragment2;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.mymeiri.R;

import java.util.List;

/**
 * 书签链接列表适配器
 * 展示频道名、延迟、源数量，支持点击打开和删除
 */
public class LiveAdapter extends RecyclerView.Adapter<LiveAdapter.ViewHolder> {

    private List<LinkItem> data;
    private final Context context;
    private OnItemClickListener onItemClickListener;

    public interface OnItemClickListener {
        void onItemClick(LinkItem item, int position);
        void onDeleteClick(LinkItem item, int position);
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.onItemClickListener = listener;
    }

    public LiveAdapter(Context context, List<LinkItem> data) {
        this.context = context;
        this.data = data;
    }

    public void setData(List<LinkItem> newData) {
        this.data = newData;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_live, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        LinkItem item = data.get(position);

        holder.tvTitle.setText(item.getTitle());
        holder.tvUrl.setText(item.getUrl());

        // 延迟显示
        long latency = item.getPrimaryLatency();
        if (latency >= 0) {
            holder.tvLatency.setText(latency + "ms");
            if (latency < 100) {
                holder.tvLatency.setTextColor(ContextCompat.getColor(context, android.R.color.holo_green_dark));
            } else if (latency < 500) {
                holder.tvLatency.setTextColor(ContextCompat.getColor(context, android.R.color.holo_orange_dark));
            } else {
                holder.tvLatency.setTextColor(ContextCompat.getColor(context, android.R.color.holo_red_dark));
            }
        } else {
            holder.tvLatency.setText("-");
            holder.tvLatency.setTextColor(ContextCompat.getColor(context, android.R.color.darker_gray));
        }

        // 源数量显示
        int urlCount = item.getUrlCount();
        if (urlCount > 1) {
            holder.tvSourceCount.setVisibility(View.VISIBLE);
            holder.tvSourceCount.setText(urlCount + "个源");
        } else {
            holder.tvSourceCount.setVisibility(View.GONE);
        }

        // 点击打开链接
        holder.itemView.setOnClickListener(v -> {
            if (onItemClickListener != null) {
                onItemClickListener.onItemClick(item, position);
            } else {
                openInBrowser(item.getUrl());
            }
        });

        // 点击删除
        holder.ivDelete.setOnClickListener(v -> {
            if (onItemClickListener != null) {
                onItemClickListener.onDeleteClick(item, position);
            }
        });
    }

    private void openInBrowser(String url) {
        if (url == null || url.isEmpty()) return;
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://" + url;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        context.startActivity(intent);
    }

    @Override
    public int getItemCount() {
        return data == null ? 0 : data.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle;
        TextView tvUrl;
        TextView tvLatency;
        TextView tvSourceCount;
        ImageView ivDelete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tv_live_title);
            tvUrl = itemView.findViewById(R.id.tv_live_summary);
            tvLatency = itemView.findViewById(R.id.tv_latency);
            tvSourceCount = itemView.findViewById(R.id.tv_source_count);
            ivDelete = itemView.findViewById(R.id.iv_delete);
        }
    }
}
