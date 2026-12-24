package com.screenmind.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Selection;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class PanelController {
    private static final String TAG = "ScreenMind";
    private static final float PANEL_HEIGHT_RATIO = 0.72f;

    private final Context context;
    private final WindowManager wm;
    private final Handler mainHandler;

    private View panel;
    private boolean showing;
    private byte[] pendingScreenshot;
    private TextView inputView;
    private final StringBuilder inputText = new StringBuilder();
    private TextView answerView;
    private TextView captureStatus;
    private TextView copyBtn;
    private FrameLayout cardFrame;
    private boolean skipApplied;
    private boolean showPending;
    private boolean capturing;
    private int showToken;
    private boolean skipEnabled = true;
    private final ApiClient api;
    private final List<String[]> history = new ArrayList<>();
    private boolean sending;

    public void setSkipEnabled(boolean enabled) {
        this.skipEnabled = enabled;
    }

    /** Test-only: let the panel itself appear in screenshots after the backdrop has been captured. */
    public void releaseSkipForDebug() {
        if (panel == null) {
            return;
        }
        SurfaceSkip.setSkipScreenshot(panel, false);
        skipEnabled = false;
        Log.i(TAG, "debug: panel skip released for viewing");
    }

    public PanelController(Context context) {
        this.context = context;
        this.wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.api = new ApiClient(context);
    }

    public void show() {
        if (showing || showPending) {
            return;
        }
        showPending = false;
        showPanel();
        Log.i(TAG, "panel shown");
    }

    private void showPanel() {
        try {
            skipApplied = false;
            panel = buildPanel();
            int panelHeight = (int) (screenHeight() * PANEL_HEIGHT_RATIO);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    panelHeight,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN;
            if (Build.VERSION.SDK_INT >= 30) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }
            lp.setTitle("ScreenMindPanel");
            // Real-time see-through tinted glass without sampling the screen.
            // The underlying app stays live at the system compositor and the panel is
            // excluded from screenshots/recordings by SurfaceSkip.
            wm.addView(panel, lp);
            showing = true;
            if (skipEnabled) {
                scheduleSkip(panel);
            }
        } catch (Throwable t) {
            Log.e(TAG, "panel show failed", t);
            panel = null;
            showing = false;
        }
    }

    public void hide() {
        if (panel != null) {
            try {
                wm.removeView(panel);
            } catch (Throwable ignored) {
            }
        }
        panel = null;
        showing = false;
        showPending = false;
        showToken++;
        cardFrame = null;
        skipApplied = false;
        pendingScreenshot = null;
        inputText.setLength(0);
        if (inputView != null) {
            inputView.setText("");
        }
        if (captureStatus != null) {
            captureStatus.setText("未截取屏幕");
        }
        Log.i(TAG, "panel hidden; pending screenshot cleared");
    }

    public void release() {
        hide();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                context.getResources().getDisplayMetrics());
    }

    private TextView text(String s, float sizeSp, int color) {
        TextView t = new TextView(context);
        t.setShadowLayer(dp(2), 0, dp(1), 0xA0000000);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private int screenHeight() {
        if (Build.VERSION.SDK_INT >= 30) {
            return wm.getCurrentWindowMetrics().getBounds().height();
        }
        return context.getResources().getDisplayMetrics().heightPixels;
    }

    private View buildPanel() {
        int panelHeight = (int) (screenHeight() * PANEL_HEIGHT_RATIO);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Color.TRANSPARENT);

        cardFrame = new FrameLayout(context);
        cardFrame.setClipToOutline(true);
        cardFrame.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(30));
            }
        });
        // The blurred app behind the window is the only background. This layer adds
        // translucent stained-glass colour and highlights without sampling any pixels.
        StainedGlassView glass = new StainedGlassView(context);
        int transparency = PanelSettings.load(context, PanelSettings.DEFAULT_TRANSPARENCY);
        Log.i(TAG, "panel transparency=" + transparency);
        glass.setTransparency(transparency);
        cardFrame.addView(glass, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(12), dp(18), dp(14));
        card.setBackgroundColor(Color.TRANSPARENT);
        cardFrame.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.BOTTOM);
        cardLp.setMargins(0, 0, 0, 0);
        root.addView(cardFrame, cardLp);

        View handle = new View(context);
        handle.setBackground(GlassUi.handle(context));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(46), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(10);
        card.addView(handle, handleLp);

        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView orb = text("\u2726", 13, 0xFFF7FAFF);
        orb.setGravity(Gravity.CENTER);
        orb.setBackground(GlassUi.orb(context));
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        orbLp.rightMargin = dp(9);
        titleRow.addView(orb, orbLp);

        TextView title = text("屏幕助手", 21, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.02f);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(title);

        copyBtn = text("复制", 14, Color.WHITE);
        copyBtn.setGravity(Gravity.CENTER);
        copyBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        copyBtn.setBackground(GlassUi.neutralButton(context));
        copyBtn.setOnClickListener(v -> copyAnswer());
        GlassUi.addPressFeedback(copyBtn);
        titleRow.addView(copyBtn);

        TextView close = text("×", 24, 0xFFECF2FF);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, 0, 0, 0);
        close.setBackground(GlassUi.closeButton(context));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        closeLp.leftMargin = dp(8);
        close.setOnClickListener(v -> hide());
        GlassUi.addPressFeedback(close);
        titleRow.addView(close, closeLp);
        card.addView(titleRow);

        LinearLayout captureRow = new LinearLayout(context);
        captureRow.setOrientation(LinearLayout.HORIZONTAL);
        captureRow.setGravity(Gravity.CENTER_VERTICAL);
        captureRow.setPadding(0, dp(10), 0, dp(10));
        TextView captureBtn = text("截取当前屏幕", 14, Color.WHITE);
        captureBtn.setGravity(Gravity.CENTER);
        captureBtn.setPadding(dp(14), dp(9), dp(14), dp(9));
        captureBtn.setBackground(GlassUi.neutralButton(context));
        captureBtn.setOnClickListener(v -> captureScreen());
        GlassUi.addPressFeedback(captureBtn);
        captureRow.addView(captureBtn);
        captureStatus = text("未截取屏幕", 12, 0xFFD7E2FA);
        captureStatus.setGravity(Gravity.CENTER);
        captureStatus.setPadding(dp(10), dp(6), dp(10), dp(6));
        captureStatus.setBackground(GlassUi.chip(context));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.leftMargin = dp(10);
        captureRow.addView(captureStatus, statusLp);
        card.addView(captureRow);

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackground(null);
        scroll.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        answerView = text("等待提问…", 15.5f, 0xFFF2F6FF);
        answerView.setPadding(dp(2), dp(2), dp(2), dp(2));
        answerView.setLineSpacing(dp(4), 1f);
        answerView.setTextIsSelectable(true);
        scroll.addView(answerView);
        card.addView(scroll, scrollLp);

        LinearLayout inputRow = new LinearLayout(context);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);

        inputView = new TextView(context);
        inputView.setHint("输入问题…");
        inputView.setTextColor(Color.WHITE);
        inputView.setHintTextColor(0xFF9EACCA);
        inputView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        inputView.setBackground(GlassUi.input(context));
        inputView.setPadding(dp(14), dp(11), dp(14), dp(11));
        inputView.setMinHeight(dp(54));
        inputView.setMaxLines(3);
        inputView.setGravity(Gravity.CENTER_VERTICAL);
        inputView.setFocusable(false);
        inputView.setClickable(false);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.topMargin = dp(8);
        inputLp.bottomMargin = dp(8);
        inputRow.addView(inputView, inputLp);

        TextView sendBtn = text("发送", 15, Color.WHITE);
        sendBtn.setTypeface(Typeface.DEFAULT_BOLD);
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setPadding(dp(18), dp(14), dp(18), dp(14));
        sendBtn.setBackground(GlassUi.primaryButton(context));
        sendBtn.setOnClickListener(v -> onSend());
        GlassUi.addPressFeedback(sendBtn);
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sendLp.leftMargin = dp(8);
        sendLp.topMargin = dp(8);
        sendLp.bottomMargin = dp(8);
        inputRow.addView(sendBtn, sendLp);
        card.addView(inputRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String[] rows = {
                "q w e r t y u i o p",
                "a s d f g h j k l",
                "z x c v b n m",
                ". ? 退格 空格"
        };
        for (String row : rows) {
            LinearLayout rowView = new LinearLayout(context);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            for (String key : row.split(" ")) {
                TextView keyView = new TextView(context);
                keyView.setText(key);
                keyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                keyView.setTextColor(Color.WHITE);
                keyView.setGravity(Gravity.CENTER);
                keyView.setBackground(GlassUi.key(context));
                keyView.setPadding(dp(2), dp(10), dp(2), dp(10));
                keyView.setFocusable(false);
                keyView.setClickable(true);
                keyView.setOnClickListener(v -> {
                    if (key.equals("退格")) {
                        if (inputText.length() > 0) {
                            inputText.deleteCharAt(inputText.length() - 1);
                        }
                    } else if (key.equals("空格")) {
                        inputText.append(' ');
                    } else {
                        inputText.append(key);
                    }
                    if (inputView != null) {
                        inputView.setText(inputText);
                    }
                });
                GlassUi.addPressFeedback(keyView);
                LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, key.equals("空格") ? 2f : 1f);
                keyLp.setMargins(dp(2), dp(2), dp(2), dp(2));
                rowView.addView(keyView, keyLp);
            }
            card.addView(rowView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        return root;
    }

    private void captureScreen() {
        if (capturing) {
            return;
        }
        capturing = true;
        if (captureStatus != null) {
            captureStatus.setText("正在截取…");
        }
        new Thread(() -> {
            byte[] data = null;
            String error = null;
            Process p = null;
            try {
                p = RootShell.open("screencap -p");
                InputStream in = p.getInputStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                in.close();
                p.waitFor();
                data = out.toByteArray();
                if (data.length < 1000 || data[0] != (byte) 0x89 || data[1] != 0x50) {
                    error = "截图数据无效";
                    data = null;
                }
            } catch (Throwable t) {
                error = String.valueOf(t);
            } finally {
                if (p != null) {
                    p.destroy();
                }
            }
            final byte[] result = data;
            final String err = error;
            mainHandler.post(() -> {
                capturing = false;
                if (result != null) {
                    pendingScreenshot = result;
                    Log.i(TAG, "capture ok bytes=" + result.length);
                    if (captureStatus != null) {
                        captureStatus.setText("已截取（发送后清除，不保存）");
                    }
                } else {
                    Log.e(TAG, "capture failed: " + err);
                    if (captureStatus != null) {
                        captureStatus.setText("截取失败");
                    }
                    setAnswer("截取失败：" + err);
                }
            });
        }).start();
    }

    private void onSend() {
        if (sending) {
            return;
        }
        String q = inputText.toString().trim();
        if (q.isEmpty()) {
            setAnswer("请先输入问题。");
            return;
        }
        sending = true;
        final byte[] image = pendingScreenshot;
        pendingScreenshot = null;
        if (captureStatus != null) {
            captureStatus.setText(image == null ? "未截取屏幕" : "已发送（图片已丢弃，不保存）");
        }
        setAnswer("思考中…");
        Log.i(TAG, "send clicked, hasScreenshot=" + (image != null));
        api.send(q, image, history, new ApiClient.Callback() {
            @Override
            public void onSuccess(String answer) {
                mainHandler.post(() -> {
                    sending = false;
                    history.add(new String[]{"user", q});
                    history.add(new String[]{"assistant", answer});
                    if (history.size() > 12) {
                        history.subList(0, history.size() - 12).clear();
                    }
                    setAnswer(answer);
                    Log.i(TAG, "answer received chars=" + answer.length());
                    inputText.setLength(0);
                    if (inputView != null) {
                        inputView.setText("");
                    }
                });
            }

            @Override
            public void onError(String error) {
                mainHandler.post(() -> {
                    sending = false;
                    setAnswer("请求失败：" + error);
                });
            }
        });
    }

    private void setAnswer(String s) {
        if (answerView != null) {
            answerView.setText(s);
        }
    }

    private void copyAnswer() {
        if (answerView == null) {
            return;
        }
        CharSequence full = answerView.getText();
        int selStart = Selection.getSelectionStart(full);
        int selEnd = Selection.getSelectionEnd(full);
        boolean hasSelection = selStart >= 0 && selEnd >= 0 && selStart != selEnd;
        String text = hasSelection
                ? full.subSequence(Math.min(selStart, selEnd), Math.max(selStart, selEnd)).toString()
                : full.toString();
        if (text.trim().isEmpty() || "等待提问…".equals(text) || "思考中…".equals(text)) {
            return;
        }
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("ScreenMind", text));
                Log.i(TAG, "answer copied chars=" + text.length() + " selected=" + hasSelection);
                if (copyBtn != null) {
                    copyBtn.setText("已复制");
                    mainHandler.postDelayed(() -> {
                        if (copyBtn != null) {
                            copyBtn.setText("复制");
                        }
                    }, 1200);
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "copy failed", t);
        }
    }

    private void scheduleSkip(View v) {
        for (int i = 0; i < 20; i++) {
            final int delay = i * 100;
            mainHandler.postDelayed(() -> {
                if (panel == v && showing) {
                    applySkip(v);
                }
            }, delay);
        }
    }

    private void applySkip(View v) {
        if (!skipEnabled || skipApplied) {
            return;
        }
        if (!SurfaceSkip.setSkipScreenshot(v, true)) {
            Log.e(TAG, "panel applySkip failed");
            return;
        }
        skipApplied = true;
        Log.i(TAG, "panel SKIP_SCREENSHOT applied");
    }

}