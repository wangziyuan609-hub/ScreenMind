package com.screenmind.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

/** Liquid-glass material helpers: clear surfaces, specular-ish rims and press feedback. */
public final class GlassUi {
    private GlassUi() {
    }

    static float dp(Context c, float value) {
        return value * c.getResources().getDisplayMetrics().density;
    }

    private static GlassDrawable glass(Context c, int top, int bottom, int border, int gloss,
                                       float radiusDp, boolean circle) {
        return new GlassDrawable(top, bottom, border, gloss,
                dp(c, radiusDp), 1.15f * c.getResources().getDisplayMetrics().density, circle);
    }

    /** Fallback while the real backdrop lens is loading (or if AGSL is unavailable). */
    static Drawable sheet(Context c) {
        return glass(c, 0xA6151E30, 0xD60A101C, 0x80FFFFFF, 0x80FFFFFF, 30f, false);
    }

    static Drawable card(Context c) {
        return glass(c, 0xA6182133, 0xD60A101C, 0x77FFFFFF, 0x77FFFFFF, 24f, false);
    }

    /** Readability surface for answer content. Deliberately not glass. */
    static Drawable answerPanel(Context c) {
        return glass(c, 0xCC0D1422, 0xE6060A12, 0x33FFFFFF, 0x1AFFFFFF, 18f, false);
    }

    static Drawable input(Context c) {
        return glass(c, 0x48151D2C, 0x330D1320, 0x70FFFFFF, 0x4DFFFFFF, 16f, false);
    }

    static Drawable primaryButton(Context c) {
        return glass(c, 0xCC6A97FF, 0xCC6A58FF, 0xC8FFFFFF, 0x66FFFFFF, 16f, false);
    }

    /** Translucent accent layer over a lens-backed button. */
    static Drawable primaryTint(Context c) {
        return glass(c, 0x736A97FF, 0x736A58FF, 0x99FFFFFF, 0x5CFFFFFF, 16f, false);
    }

    static Drawable neutralButton(Context c) {
        return glass(c, 0x4A1B2434, 0x33101624, 0x99FFFFFF, 0x5CFFFFFF, 16f, false);
    }

    static Drawable key(Context c) {
        return glass(c, 0x38151D2C, 0x240D1320, 0x66FFFFFF, 0x40FFFFFF, 12f, false);
    }

    static Drawable chip(Context c) {
        return glass(c, 0x4D141D30, 0x33161F33, 0x707AA7FF, 0x407DB8FF, 18f, false);
    }

    static Drawable statusChip(Context c) {
        return glass(c, 0x40141D30, 0x2A161F33, 0x667AA7FF, 0x387DB8FF, 20f, false);
    }

    static Drawable closeButton(Context c) {
        return glass(c, 0x44151D2C, 0x33101624, 0x99FFFFFF, 0x5CFFFFFF, 0f, true);
    }

    static Drawable orb(Context c) {
        return glass(c, 0xAA6EA8FF, 0xAA5B4DFF, 0xD9FFFFFF, 0x88EAF6FF, 0f, true);
    }

    static Drawable handle(Context c) {
        return glass(c, 0x66FFFFFF, 0x33FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 2f, false);
    }

    static Drawable dialog(Context c) {
        return glass(c, 0xE61B2440, 0xE60A1020, 0x66FFFFFF, 0x4DFFFFFF, 26f, false);
    }

    /** Apply cross-window blur when the ROM supports it; otherwise the fallback remains translucent. */
    static void enableWindowBlur(Activity activity, int radiusDp) {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        try {
            WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null && !wm.isCrossWindowBlurEnabled()) {
                return;
            }
            Window window = activity.getWindow();
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lp.setBlurBehindRadius((int) dp(activity, radiusDp));
            window.setAttributes(lp);
        } catch (Throwable ignored) {
        }
    }

    static void enableOverlayBlur(Context c, WindowManager wm, WindowManager.LayoutParams lp, int radiusDp) {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        try {
            if (!wm.isCrossWindowBlurEnabled()) {
                return;
            }
            lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lp.setBlurBehindRadius((int) dp(c, radiusDp));
        } catch (Throwable ignored) {
        }
    }

    static void gradientText(TextView view, int topColor, int bottomColor) {
        view.getPaint().setShader(new LinearGradient(0f, 0f, 0f, view.getTextSize() * 1.12f,
                topColor, bottomColor, Shader.TileMode.CLAMP));
    }

    /** A little liquid press response without stealing the click. */
    static void addPressFeedback(View view) {
        view.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            }
            return false;
        });
    }

    static ColorStateList switchThumb(Context c) {
        return new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{0xFFFFFFFF, 0xFFE2EAF9});
    }

    static ColorStateList switchTrack(Context c) {
        return new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{0xB85D8DFF, 0x8C6D7FA6});
    }
}
