package com.screenmind.app;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Loads the real system wallpaper for the main screen so the activity never falls
 * back to an opaque black window. The wallpaper is only read for display; it is not
 * written, uploaded or stored as a file.
 */
final class SystemWallpaper {
    private static final String TAG = "ScreenMind";
    private static final int SCRIM = 0x80000000; // 50% black, keeps the wallpaper visible while preserving contrast

    private SystemWallpaper() {
    }

    static Bitmap loadBackdrop(Context context) {
        Bitmap source = decodeWallpaperFile();
        if (source == null) {
            source = decodeWallpaperManager(context);
        }
        if (source == null) {
            return null;
        }
        try {
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            int w = Math.max(1, dm.widthPixels);
            int h = Math.max(1, dm.heightPixels);
            int sw = source.getWidth();
            int sh = source.getHeight();
            float scale = Math.max(w / (float) sw, h / (float) sh);
            float cropW = w / scale;
            float cropH = h / scale;
            float left = (sw - cropW) * 0.5f;
            float top = (sh - cropH) * 0.5f;
            Rect src = new Rect((int) left, (int) top, (int) (left + cropW), (int) (top + cropH));
            Rect dst = new Rect(0, 0, w, h);
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(source, src, dst, paint);
            canvas.drawColor(SCRIM);
            return out;
        } catch (Throwable t) {
            Log.e(TAG, "wallpaper backdrop composition failed", t);
            return null;
        } finally {
            source.recycle();
        }
    }

    private static Bitmap decodeWallpaperFile() {
        Process p = null;
        try {
            p = RootShell.open("cat /data/system/users/0/wallpaper");
            InputStream in = p.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream(4 * 1024 * 1024);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            p.waitFor();
            byte[] data = out.toByteArray();
            if (data.length < 32) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Throwable t) {
            Log.w(TAG, "wallpaper file unavailable, trying WallpaperManager", t);
            return null;
        } finally {
            if (p != null) {
                p.destroy();
            }
        }
    }

    private static Bitmap decodeWallpaperManager(Context context) {
        try {
            Drawable d = WallpaperManager.getInstance(context).getDrawable();
            if (d instanceof BitmapDrawable) {
                Bitmap b = ((BitmapDrawable) d).getBitmap();
                if (b != null) {
                    return b.copy(Bitmap.Config.ARGB_8888, false);
                }
            }
            if (d != null) {
                int w = Math.max(1, d.getIntrinsicWidth());
                int h = Math.max(1, d.getIntrinsicHeight());
                Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                d.setBounds(0, 0, w, h);
                d.draw(c);
                return b;
            }
        } catch (Throwable t) {
            Log.w(TAG, "wallpaper manager unavailable", t);
        }
        return null;
    }
}
