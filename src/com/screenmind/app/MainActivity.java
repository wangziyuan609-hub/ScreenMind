package com.screenmind.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final String TAG = "ScreenMind";

    private SharedPreferences prefs;
    private Switch switchView;
    private TextView statusView;
    private SeekBar transparencySeek;
    private TextView transparencyValue;
    private TextView transparencyHint;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean updating;
    private boolean serviceReady;
    private volatile boolean restoring;
    private Runnable fallback;
    private final List<LiquidGlassView> lensViews = new ArrayList<>();
    private Bitmap mainBackdrop;
    private long ignoreServiceSyncUntil;
    private final Runnable serviceWatch = new Runnable() {
        @Override
        public void run() {
            syncSwitchWithService();
            handler.postDelayed(this, 2000);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!AssistantService.ACTION_STATE.equals(intent.getAction())) {
                return;
            }
            String state = intent.getStringExtra("state");
            if ("ready".equals(state)) {
                serviceReady = true;
                setStatus("运行中：音量上开面板、音量下关面板");
                setSwitch(true);
                restorePolicy();
                if (fallback != null) {
                    handler.removeCallbacks(fallback);
                }
            } else if ("stopped".equals(state)) {
                serviceReady = false;
                setStatus("已关闭");
                setSwitch(false);
                prefs.edit().putBoolean("enabled", false).apply();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("screenmind", Context.MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowManager.LayoutParams wlp = getWindow().getAttributes();
            wlp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(wlp);
        }
        mainBackdrop = SystemWallpaper.loadBackdrop(this);

        FrameLayout root = new FrameLayout(this);
        if (mainBackdrop != null) {
            root.setBackground(new BitmapDrawable(getResources(), mainBackdrop));
        } else {
            root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFF223150, 0xFF121A2B}));
        }

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setVerticalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        root.addView(scroller, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(22), dp(58), dp(22), dp(30));
        scroller.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView orb = new TextView(this);
        orb.setText("\u2726");
        orb.setTextColor(0xFFF7FAFF);
        orb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        orb.setGravity(Gravity.CENTER);
        orb.setBackground(GlassUi.orb(this));
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(dp(54), dp(54));
        orbLp.bottomMargin = dp(12);
        content.addView(orb, orbLp);

        TextView title = new TextView(this);
        title.setText("ScreenMind");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.01f);
        title.setShadowLayer(dp(8), 0, dp(2), 0x90000000);
        GlassUi.gradientText(title, 0xFFFFFFFF, 0xFFA8C4FF);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("\u5c4f\u5e55\u9690\u8eab\u95ee\u7b54\u52a9\u624b");
        subtitle.setTextColor(0xFFC0CDE8);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setLetterSpacing(0.10f);
        subtitle.setShadowLayer(dp(4), 0, dp(1), 0x80000000);
        subtitle.setPadding(0, dp(5), 0, dp(18));
        content.addView(subtitle);

        statusView = new TextView(this);
        statusView.setText("已关闭");
        statusView.setTextColor(0xFFE1EBFF);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(dp(16), dp(8), dp(16), dp(8));
        statusView.setBackground(GlassUi.statusChip(this));
        statusView.setShadowLayer(dp(2), 0, dp(1), 0xA0000000);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.bottomMargin = dp(18);
        content.addView(statusView, statusLp);

        GlassFrameLayout switchCard = new GlassFrameLayout(this);
        addLens(switchCard, 24f, 18f, 34f);

        LinearLayout switchRow = new LinearLayout(this);
        switchRow.setOrientation(LinearLayout.HORIZONTAL);
        switchRow.setGravity(Gravity.CENTER_VERTICAL);
        switchRow.setPadding(dp(18), dp(17), dp(14), dp(17));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView label = new TextView(this);
        label.setText("后台助手");
        label.setTextColor(Color.WHITE);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        label.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        labels.addView(label);
        TextView desc = new TextView(this);
        desc.setText("音量上开 \u00b7 音量下关 \u00b7 不抢焦点");
        desc.setTextColor(0xFFD6E1F7);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        desc.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        desc.setPadding(0, dp(4), 0, 0);
        labels.addView(desc);
        switchRow.addView(labels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        switchView = new Switch(this);
        switchView.setText("");
        switchView.setShowText(false);
        switchView.setThumbTintList(GlassUi.switchThumb(this));
        switchView.setTrackTintList(GlassUi.switchTrack(this));
        switchView.setPadding(dp(6), dp(4), dp(6), dp(4));
        switchRow.addView(switchView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        switchCard.addView(switchRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(switchCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Opacity of the volume-key menu itself. The value is saved whenever the user
        // releases the slider, and applies the next time the panel opens.
        GlassFrameLayout opacityCard = new GlassFrameLayout(this);
        addLens(opacityCard, 24f, 18f, 34f);

        LinearLayout opacityContent = new LinearLayout(this);
        opacityContent.setOrientation(LinearLayout.VERTICAL);
        opacityContent.setPadding(dp(18), dp(14), dp(18), dp(10));

        LinearLayout opacityHeader = new LinearLayout(this);
        opacityHeader.setOrientation(LinearLayout.HORIZONTAL);
        opacityHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView opacityLabel = new TextView(this);
        opacityLabel.setText("面板透明度");
        opacityLabel.setTextColor(Color.WHITE);
        opacityLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        opacityLabel.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        opacityLabel.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        opacityHeader.addView(opacityLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final int savedTransparency = PanelSettings.load(this, PanelSettings.DEFAULT_TRANSPARENCY);
        transparencyValue = new TextView(this);
        transparencyValue.setText(savedTransparency + "%");
        transparencyValue.setTextColor(0xFFF1F6FF);
        transparencyValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        transparencyValue.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        transparencyValue.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        opacityHeader.addView(transparencyValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        opacityContent.addView(opacityHeader, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        transparencySeek = new SeekBar(this);
        transparencySeek.setMax(100);
        transparencySeek.setProgress(savedTransparency);
        transparencySeek.setProgressTintList(ColorStateList.valueOf(0xFFB9D2FF));
        transparencySeek.setThumbTintList(ColorStateList.valueOf(0xFFF7FAFF));
        transparencySeek.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
        transparencySeek.setPadding(0, dp(6), 0, 0);
        transparencySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (transparencyValue != null) {
                    transparencyValue.setText(progress + "%");
                }
                if (fromUser) {
                    PanelSettings.save(MainActivity.this, progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                PanelSettings.save(MainActivity.this, seekBar.getProgress());
                if (transparencyHint != null) {
                    transparencyHint.setText("已保存 · 越高越透");
                }
            }
        });
        opacityContent.addView(transparencySeek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        transparencyHint = new TextView(this);
        transparencyHint.setText("越高越透 · 100% 全透明 · 自动保存");
        transparencyHint.setTextColor(0xFFC8D5EE);
        transparencyHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        transparencyHint.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        transparencyHint.setPadding(0, dp(2), 0, 0);
        opacityContent.addView(transparencyHint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        opacityCard.addView(opacityContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams opacityLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        opacityLp.topMargin = dp(14);
        content.addView(opacityCard, opacityLp);

        GlassFrameLayout noteCard = new GlassFrameLayout(this);
        addLens(noteCard, 24f, 18f, 34f);

        LinearLayout noteContent = new LinearLayout(this);
        noteContent.setOrientation(LinearLayout.VERTICAL);
        noteContent.setPadding(dp(18), dp(16), dp(18), dp(16));
        TextView noteLabel = new TextView(this);
        noteLabel.setText("使用说明");
        noteLabel.setTextColor(0xFFE1EAFB);
        noteLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        noteLabel.setLetterSpacing(0.12f);
        noteLabel.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        noteContent.addView(noteLabel);
        TextView note = new TextView(this);
        note.setText("开启后：音量上键开面板，音量下键关面板。\n" +
                "硬件音量键会被占用，屏幕上的音量调节仍可用。\n" +
                "首次开启会请求 root 授权，请点允许。\n" +
                "截图只在当次请求内存中处理，不保存。");
        note.setTextColor(0xFFD1DDF5);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setLineSpacing(dp(4), 1f);
        note.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
        note.setPadding(0, dp(8), 0, 0);
        noteContent.addView(note);
        noteCard.addView(noteContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(14);
        content.addView(noteCard, noteLp);

        TextView apiBtn = new TextView(this);
        apiBtn.setText("API 设置 \u00b7 DeepSeek");
        apiBtn.setTextColor(Color.WHITE);
        apiBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        apiBtn.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        apiBtn.setGravity(Gravity.CENTER);
        apiBtn.setPadding(dp(16), dp(15), dp(16), dp(15));
        apiBtn.setBackground(GlassUi.primaryTint(this));
        apiBtn.setShadowLayer(dp(3), 0, dp(1), 0x90000000);
        apiBtn.setOnClickListener(v -> showApiSettings());
        GlassUi.addPressFeedback(apiBtn);
        GlassFrameLayout apiFrame = new GlassFrameLayout(this);
        addLens(apiFrame, 16f, 12f, 22f);
        apiFrame.addView(apiBtn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams apiLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        apiLp.topMargin = dp(16);
        content.addView(apiFrame, apiLp);

        TextView footer = new TextView(this);
        footer.setText("SCREENMIND \u00b7 截图仅驻内存");
        footer.setTextColor(0xFF8F9DBA);
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        footer.setLetterSpacing(0.14f);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(18), 0, 0);
        content.addView(footer);

        setContentView(root);

        switchView.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updating) {
                return;
            }
            if (isChecked) {
                startAssistant();
            } else {
                stopAssistant();
            }
        });

        IntentFilter filter = new IntentFilter(AssistantService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }

        boolean enabled = prefs.getBoolean("enabled", false);
        boolean running = isAssistantServiceRunning();
        setSwitch(enabled && running);
        if (enabled && running) {
            serviceReady = true;
            setStatus("运行中：音量上开面板、音量下关面板");
        } else if (enabled) {
            prefs.edit().putBoolean("enabled", false).apply();
            setStatus("已关闭（后台已结束）");
            restorePolicy();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(serviceWatch);
        handler.post(serviceWatch);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(serviceWatch);
        super.onPause();
    }

    private boolean isAssistantServiceRunning() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                for (ActivityManager.RunningServiceInfo info : am.getRunningServices(1000)) {
                    if (AssistantService.class.getName().equals(info.service.getClassName())
                            && info.pid != 0) {
                        return true;
                    }
                }
                for (ActivityManager.RunningAppProcessInfo process : am.getRunningAppProcesses()) {
                    if (process.processName != null
                            && process.processName.endsWith(":assistant")) {
                        return true;
                    }
                }
            }
        } catch (Throwable t) {
            android.util.Log.w(TAG, "service liveness check failed", t);
        }
        return false;
    }

    private void syncSwitchWithService() {
        if (SystemClock.uptimeMillis() < ignoreServiceSyncUntil) {
            return;
        }
        boolean enabled = prefs.getBoolean("enabled", false);
        boolean running = isAssistantServiceRunning();
        if (enabled && running) {
            serviceReady = true;
            if (!switchView.isChecked()) {
                setSwitch(true);
            }
        } else if (enabled) {
            prefs.edit().putBoolean("enabled", false).apply();
            serviceReady = false;
            setSwitch(false);
            setStatus("已关闭（后台已结束）");
            restorePolicy();
        } else if (!running && switchView.isChecked()) {
            serviceReady = false;
            setSwitch(false);
            setStatus("已关闭（后台已结束）");
        }
    }

    private void addLens(GlassFrameLayout frame, float radiusDp,
                         float refractionHeightDp, float refractionOffsetDp) {
        if (!LiquidGlassView.isSupported()) {
            return;
        }
        LiquidGlassView lens = new LiquidGlassView(this);
        lens.setCornerRadiusDp(radiusDp);
        lens.setEffectParams(0.01f, refractionHeightDp, refractionOffsetDp, 0.5f, 0.02f);
        if (mainBackdrop != null) {
            lens.setBackdrop(mainBackdrop);
        }
        lensViews.add(lens);
        frame.setLensBackground(lens);
    }

    private void startBackdropCapture(final View anchor) {
        if (!LiquidGlassView.isSupported() || lensViews.isEmpty()) {
            return;
        }
        anchor.postDelayed(() -> {
            final View decor = getWindow().getDecorView();
            if (!SurfaceSkip.setSkipScreenshot(decor, true)) {
                return;
            }
            new Thread(() -> {
                Bitmap bitmap = null;
                try {
                    bitmap = ScreenCapture.captureBitmap();
                } catch (Throwable t) {
                    android.util.Log.e(TAG, "main backdrop capture failed", t);
                }
                final Bitmap finalResult = bitmap;
                runOnUiThread(() -> {
                    SurfaceSkip.setSkipScreenshot(decor, false);
                    if (finalResult == null || isFinishing()) {
                        return;
                    }
                    android.util.Log.i(TAG, "main glass backdrop ready " + finalResult.getWidth() + "x" + finalResult.getHeight());
                    for (LiquidGlassView lens : lensViews) {
                        lens.setBackdrop(finalResult);
                        if (lens.getParent() instanceof ViewGroup) {
                            ((ViewGroup) lens.getParent()).setBackground(null);
                        }
                    }
                });
            }).start();
        }, 220);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(receiver);
        } catch (Throwable ignored) {
        }
        if (fallback != null) {
            handler.removeCallbacks(fallback);
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private void setStatus(String text) {
        if (statusView != null) {
            statusView.setText(text);
        }
    }

    private void setSwitch(boolean checked) {
        updating = true;
        switchView.setChecked(checked);
        updating = false;
    }

    private void startAssistant() {
        serviceReady = false;
        ignoreServiceSyncUntil = SystemClock.uptimeMillis() + 6000;
        setStatus("正在启动，请在手机上点允许 root 授权…");
        setSwitch(true);

        String pkg = getPackageName();
        String cmd = "appops set " + pkg + " SYSTEM_ALERT_WINDOW allow; " +
                "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS; " +
                RootShell.POLICY_CMD;

        new Thread(() -> {
            RootShell.Result result = RootShell.run(cmd, 20000);
            android.util.Log.i(TAG, "root result code=" + result.code + " out=" + result.output);
            runOnUiThread(() -> {
                if (result.code != 0) {
                    setStatus("root 授权失败：请检查 SukiSU 是否允许 ScreenMind");
                    setSwitch(false);
                    prefs.edit().putBoolean("enabled", false).apply();
                    return;
                }
                setStatus("正在启动助手…");
                prefs.edit().putBoolean("enabled", true).commit();
                Intent intent = new Intent(MainActivity.this, AssistantService.class)
                        .setAction(AssistantService.ACTION_START);
                startForegroundService(intent);
                scheduleFallback();
            });
        }).start();
    }

    private EditText apiField(String hint, String value) {
        EditText field = new EditText(this);
        field.setHint(hint);
        if (value != null && !value.isEmpty()) {
            field.setText(value);
        }
        field.setSingleLine(true);
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(0xFF9EACCA);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        field.setPadding(dp(14), dp(11), dp(14), dp(11));
        field.setBackground(GlassUi.input(this));
        return field;
    }

    private TextView apiLabel(String label) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(0xFFC7D3EE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setPadding(dp(2), dp(8), dp(2), dp(5));
        return view;
    }

    private void showApiSettings() {
        FrameLayout outer = new FrameLayout(this);
        outer.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(20), dp(22), dp(18));
        card.setBackground(GlassUi.dialog(this));
        outer.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("DeepSeek API");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        card.addView(title);

        card.addView(apiLabel("接口地址"));
        final EditText base = apiField("https://api.deepseek.com",
                prefs.getString("base_url", "https://api.deepseek.com"));
        card.addView(base);

        card.addView(apiLabel("模型"));
        final EditText model = apiField("deepseek-flash",
                prefs.getString("model", "deepseek-flash"));
        card.addView(model);

        card.addView(apiLabel("API Key（留空不修改）"));
        final EditText key = apiField("API Key", "");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(key);

        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonRow.setPadding(0, dp(16), 0, 0);

        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextColor(0xFFDCE6FA);
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(14), dp(12), dp(14), dp(12));
        cancel.setBackground(GlassUi.neutralButton(this));
        cancel.setOnClickListener(v -> ((AlertDialog) v.getTag()).dismiss());

        TextView save = new TextView(this);
        save.setText("保存");
        save.setTextColor(Color.WHITE);
        save.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        save.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        save.setGravity(Gravity.CENTER);
        save.setPadding(dp(14), dp(12), dp(14), dp(12));
        save.setBackground(GlassUi.primaryButton(this));

        buttonRow.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        saveLp.leftMargin = dp(10);
        buttonRow.addView(save, saveLp);
        card.addView(buttonRow);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(outer)
                .create();
        cancel.setTag(dialog);
        save.setOnClickListener(v -> {
            SharedPreferences.Editor editor = prefs.edit();
            String b = base.getText().toString().trim();
            String m = model.getText().toString().trim();
            String k = key.getText().toString().trim();
            if (!b.isEmpty()) {
                editor.putString("base_url", b);
            }
            if (!m.isEmpty()) {
                editor.putString("model", m);
            }
            if (!k.isEmpty()) {
                editor.putString("api_key", k);
            }
            editor.apply();
            setStatus("API 设置已保存（重新开关助手后生效）");
            dialog.dismiss();
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.55f);
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
                    if (wm != null && wm.isCrossWindowBlurEnabled()) {
                        WindowManager.LayoutParams wlp = window.getAttributes();
                        wlp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                        wlp.setBlurBehindRadius(dp(28));
                        window.setAttributes(wlp);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void scheduleFallback() {
        if (fallback != null) {
            handler.removeCallbacks(fallback);
        }
        fallback = () -> {
            restorePolicy();
            if (!serviceReady) {
                setStatus("助手没有就绪，请重新开关一次");
            }
        };
        handler.postDelayed(fallback, 6000);
    }

    private void stopAssistant() {
        serviceReady = false;
        setStatus("正在关闭…");
        stopService(new Intent(this, AssistantService.class));
        restorePolicy();
        prefs.edit().putBoolean("enabled", false).apply();
        setSwitch(false);
        setStatus("已关闭");
    }

    private void restorePolicy() {
        if (restoring) {
            return;
        }
        restoring = true;
        new Thread(() -> {
            try {
                RootShell.run(RootShell.RESTORE_CMD, 10000);
            } finally {
                restoring = false;
            }
        }).start();
    }
}
