package com.example.mockexam;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String TAG = "MockExam";
    private boolean armed = false;
    private boolean failed = false;
    private boolean strict = true;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        strict = getIntent().getBooleanExtra("strict", true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(20, 90, 140));
        TextView title = new TextView(this);
        title.setText("MOCK EXAM - NO QUESTIONS");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);
        status = new TextView(this);
        status.setText("运行中（严格模式：" + (strict ? "开启" : "关闭") + "）");
        status.setTextColor(Color.WHITE);
        status.setTextSize(20);
        status.setGravity(Gravity.CENTER);
        root.addView(title);
        root.addView(status);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                registerScreenCaptureCallback(getMainExecutor(), new Activity.ScreenCaptureCallback() {
                    @Override
                    public void onScreenCaptured() {
                        onCheat("screenshot_callback");
                    }
                });
            } catch (Throwable t) {
                Log.e(TAG, "注册截屏回调失败：" + t);
            }
        }
        Log.i(TAG, "已创建（严格模式：" + (strict ? "开启" : "关闭") + "）");
    }

    @Override
    protected void onResume() {
        super.onResume();
        armed = false;
        Log.i(TAG, "已恢复（严格模式：" + (strict ? "开启" : "关闭") + "）");
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            armed = true;
            Log.i(TAG, "焦点已获得");
            return;
        }
        if (armed && strict && !isFinishing()) {
            onCheat("focus_lost");
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (armed && !isFinishing()) {
            Log.e(TAG, "检测到违规，原因：" + reasonLabel("app_background"));
        }
    }

    private String reasonLabel(String reason) {
        if ("screenshot_callback".equals(reason)) return "截屏回调";
        if ("focus_lost".equals(reason)) return "失去焦点";
        if ("app_background".equals(reason)) return "退到后台";
        return "未知原因";
    }

    private void onCheat(String reason) {
        if (failed) return;
        failed = true;
        Log.e(TAG, "检测到违规，原因：" + reasonLabel(reason));
        if (status != null) status.setText("检测到违规，考试结束：" + reasonLabel(reason));
        finishAndRemoveTask();
    }
}
