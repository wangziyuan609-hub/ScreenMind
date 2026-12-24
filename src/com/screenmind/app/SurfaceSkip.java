package com.screenmind.app;

import android.util.Log;
import android.view.SurfaceControl;
import android.view.SurfaceControl.Transaction;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Marks a window's SurfaceControl as skipped by screenshots (used while capturing a backdrop). */
public final class SurfaceSkip {
    private static final String TAG = "ScreenMind";

    private SurfaceSkip() {
    }

    public static boolean setSkipScreenshot(View view, boolean skip) {
        try {
            View root = view.getRootView();
            Object parent = root.getParent();
            if (parent == null) {
                return false;
            }
            Field f = parent.getClass().getDeclaredField("mSurfaceControl");
            f.setAccessible(true);
            SurfaceControl surfaceControl = (SurfaceControl) f.get(parent);
            if (surfaceControl == null) {
                return false;
            }
            Transaction tx = new Transaction();
            Method m = Transaction.class.getMethod("setSkipScreenshot", SurfaceControl.class, boolean.class);
            m.setAccessible(true);
            m.invoke(tx, surfaceControl, skip);
            tx.apply();
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "surface skip failed", t);
            return false;
        }
    }
}
