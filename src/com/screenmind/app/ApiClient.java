package com.screenmind.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class ApiClient {
    public interface Callback {
        void onSuccess(String answer);

        void onError(String error);
    }

    private static final String TAG = "ScreenMind";
    private final Context context;

    public ApiClient(Context context) {
        this.context = context;
    }

    public void send(final String question, final byte[] image,
                     List<String[]> history, final Callback callback) {
        final List<String[]> hist = new ArrayList<>();
        if (history != null) {
            for (String[] h : history) {
                if (h != null && h.length >= 2) {
                    hist.add(new String[]{h[0], h[1]});
                }
            }
        }

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                SharedPreferences prefs = context.getSharedPreferences("screenmind", Context.MODE_PRIVATE);
                String key = prefs.getString("api_key", "").trim();
                if (key.isEmpty()) {
                    callback.onError("未配置 DeepSeek API Key，请在主界面点「API 设置」填写。");
                    return;
                }
                String base = prefs.getString("base_url", "https://api.deepseek.com").trim();
                if (base.endsWith("/")) {
                    base = base.substring(0, base.length() - 1);
                }
                if (base.isEmpty()) {
                    base = "https://api.deepseek.com";
                }
                String url = base.endsWith("/chat/completions") ? base : base + "/chat/completions";
                String model = prefs.getString("model", "deepseek-flash").trim();
                if (model.isEmpty()) {
                    model = "deepseek-flash";
                }

                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "system").put("content",
                        "你是屏幕问答助手。用户会提供当前屏幕截图和问题。请结合截图内容，用中文简洁准确地回答用户的问题；不要复述图片，不要编造截图中没有的信息。"));
                for (String[] h : hist) {
                    messages.put(new JSONObject().put("role", h[0]).put("content", h[1]));
                }

                JSONObject user = new JSONObject();
                user.put("role", "user");
                if (image != null) {
                    JSONArray content = new JSONArray();
                    content.put(new JSONObject().put("type", "text").put("text", question));
                    String b64 = Base64.encodeToString(image, Base64.NO_WRAP);
                    JSONObject imageUrl = new JSONObject();
                    imageUrl.put("url", "data:image/png;base64," + b64);
                    imageUrl.put("detail", "high");
                    content.put(new JSONObject().put("type", "image_url").put("image_url", imageUrl));
                    user.put("content", content);
                } else {
                    user.put("content", question);
                }
                messages.put(user);

                JSONObject root = new JSONObject();
                root.put("model", model);
                root.put("messages", messages);
                root.put("stream", false);

                byte[] body = root.toString().getBytes(StandardCharsets.UTF_8);
                URL u = new URL(url);
                conn = (HttpURLConnection) u.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(120000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setRequestProperty("Authorization", "Bearer " + key);
                conn.setFixedLengthStreamingMode(body.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body);
                }

                int code = conn.getResponseCode();
                InputStream stream = (code >= 200 && code < 300)
                        ? conn.getInputStream() : conn.getErrorStream();
                String response = readAll(stream);
                if (code < 200 || code >= 300) {
                    callback.onError(truncate(response, 500));
                    return;
                }
                JSONObject result = new JSONObject(response);
                JSONArray choices = result.optJSONArray("choices");
                if (choices == null || choices.length() == 0) {
                    callback.onError(truncate(response, 500));
                    return;
                }
                JSONObject message = choices.getJSONObject(0).optJSONObject("message");
                String answer = message == null ? "" : message.optString("content", "");
                if (answer == null || answer.trim().isEmpty()) {
                    callback.onError("模型没有返回文本内容");
                    return;
                }
                callback.onSuccess(answer);
            } catch (Throwable t) {
                Log.w(TAG, "api request failed: " + t.getClass().getSimpleName());
                callback.onError(String.valueOf(t.getMessage() == null ? t : t.getMessage()));
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
