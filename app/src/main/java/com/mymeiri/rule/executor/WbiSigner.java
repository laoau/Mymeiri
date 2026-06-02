package com.mymeiri.rule.executor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mymeiri.util.AppLogger;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Bilibili WBI 签名工具
 * <p>
 * Bilibili 的部分 API 接口需要 WBI 签名（w_rid + wts）
 * 签名算法：从 nav API 获取 img_key 和 sub_key，
 * 排序拼接后作为 mixin_key，对参数排序后拼接计算 MD5。
 * </p>
 */
public class WbiSigner {

    private static final String TAG = "WbiSigner";

    private static String cachedImgKey;
    private static String cachedSubKey;
    private static long lastKeyFetchTime;
    private static final long KEY_CACHE_TTL = 3600_000L; // 1 小时

    private static final String NAV_API_URL = "https://api.bilibili.com/x/web-interface/nav";
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36";

    /**
     * 对 Bilibili API URL 进行 WBI 签名
     *
     * @param url 原始 URL（含查询参数）
     * @return 签名后的 URL，如果不是 Bilibili API 则返回原 URL
     */
    public static String sign(String url) {
        if (url == null || url.isEmpty()) return url;
        if (!url.contains("api.bilibili.com") && !url.contains("api.bilibili.com")) return url;
        // 已经有签名则跳过
        if (url.contains("w_rid=")) return url;

        try {
            String[] imgSub = getKeys();
            if (imgSub == null) return url;

            String mixinKey = makeMixinKey(imgSub[0], imgSub[1]);

            // 解析 URL 参数
            String baseUrl;
            String queryString;
            int qIdx = url.indexOf("?");
            if (qIdx > 0) {
                baseUrl = url.substring(0, qIdx);
                queryString = url.substring(qIdx + 1);
            } else {
                return url; // 没有参数，不需要签名
            }

            // 解析已有参数并排序
            List<Param> params = new ArrayList<>();
            for (String pair : queryString.split("&")) {
                if (pair.isEmpty()) continue;
                int eqIdx = pair.indexOf("=");
                if (eqIdx > 0) {
                    String key = pair.substring(0, eqIdx);
                    String value = pair.substring(eqIdx + 1);
                    params.add(new Param(key, value));
                } else {
                    params.add(new Param(pair, ""));
                }
            }

            // 添加 wts
            long wts = System.currentTimeMillis() / 1000;
            params.add(new Param("wts", String.valueOf(wts)));

            // 按 key 排序
            Collections.sort(params, new Comparator<Param>() {
                @Override
                public int compare(Param a, Param b) {
                    return a.key.compareTo(b.key);
                }
            });

            // 构建签名串
            StringBuilder signBuilder = new StringBuilder();
            for (int i = 0; i < params.size(); i++) {
                Param p = params.get(i);
                signBuilder.append(p.key).append("=").append(p.value);
                if (i < params.size() - 1) {
                    signBuilder.append("&");
                }
            }
            signBuilder.append(mixinKey);

            // 计算 w_rid
            String wRid = md5(signBuilder.toString());

            // 构建新 URL
            StringBuilder newUrl = new StringBuilder(baseUrl).append("?");
            for (int i = 0; i < params.size(); i++) {
                Param p = params.get(i);
                newUrl.append(p.key).append("=").append(p.value);
                if (i < params.size() - 1) {
                    newUrl.append("&");
                }
            }
            newUrl.append("&w_rid=").append(wRid);

            return newUrl.toString();
        } catch (Exception e) {
            AppLogger.e(TAG, "sign 失败", e);
            return url;
        }
    }

    /** 从 nav API 获取 WBI 密钥 */
    private static String[] getKeys() {
        long now = System.currentTimeMillis();
        if (cachedImgKey != null && cachedSubKey != null
                && (now - lastKeyFetchTime) < KEY_CACHE_TTL) {
            return new String[]{cachedImgKey, cachedSubKey};
        }

        try {
            URL navUrl = new URL(NAV_API_URL);
            HttpURLConnection conn = (HttpURLConnection) navUrl.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getResponseCode() == 200
                            ? conn.getInputStream() : conn.getErrorStream()));
            StringBuilder resp = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                resp.append(line);
            }
            reader.close();

            JsonObject json = JsonParser.parseString(resp.toString()).getAsJsonObject();
            if (json.get("code").getAsInt() != 0) {
                return null;
            }

            JsonObject data = json.getAsJsonObject("data");
            if (data == null) return null;

            // 从 wbi_img_url 提取 img_key
            // URL 格式: https://i0.hdslb.com/bfs/wbi/7cd084941388f0112fc11c1bb7c0c1e5.png
            String imgUrl = data.get("wbi_img_url").getAsString();
            String subUrl = data.get("wbi_img_sub_url").getAsString();
            // 如果 sub_url 不可用，尝试从其他字段获取

            String imgKey = extractKeyFromUrl(imgUrl);
            String subKey = extractKeyFromUrl(subUrl);

            if (imgKey == null || subKey == null) return null;

            cachedImgKey = imgKey;
            cachedSubKey = subKey;
            lastKeyFetchTime = now;

            return new String[]{imgKey, subKey};
        } catch (Exception e) {
            AppLogger.e(TAG, "getKeys 失败", e);
            return null;
        }
    }

    /** 从 wbi_img_url 中提取 key（取最后一个 / 和 . 之间的部分） */
    private static String extractKeyFromUrl(String url) {
        if (url == null) return null;
        int lastSlash = url.lastIndexOf("/");
        int dot = url.lastIndexOf(".");
        if (lastSlash >= 0 && dot > lastSlash) {
            return url.substring(lastSlash + 1, dot);
        }
        return null;
    }

    /**
     * 生成 mixin_key
     * 算法：对两个 key 排序后拼接
     */
    private static String makeMixinKey(String imgKey, String subKey) {
        List<String> keys = new ArrayList<>();
        keys.add(imgKey);
        keys.add(subKey);
        Collections.sort(keys);
        return keys.get(0) + keys.get(1);
    }

    /** MD5 计算 */
    private static String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("MD5 error", e);
        }
    }

    /** 参数键值对 */
    private static class Param {
        final String key;
        final String value;

        Param(String key, String value) {
            this.key = key;
            this.value = value;
        }
    }
}
