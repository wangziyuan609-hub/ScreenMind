package com.screenmind.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Root screencap helper shared by the question capture and the glass backdrop capture. */
public final class ScreenCapture {
    private ScreenCapture() {
    }

    public static byte[] capturePng() throws Exception {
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
            byte[] data = out.toByteArray();
            if (data.length < 1000 || data[0] != (byte) 0x89 || data[1] != 0x50) {
                throw new IllegalStateException("screencap data invalid");
            }
            return data;
        } finally {
            if (p != null) {
                p.destroy();
            }
        }
    }

    /** Faster path for the backdrop: raw RGBA screencap avoids PNG compression and Java decode. */
    public static Bitmap captureBitmap() throws Exception {
        Process p = null;
        byte[] data;
        try {
            p = RootShell.open("screencap");
            InputStream in = p.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            p.waitFor();
            data = out.toByteArray();
        } finally {
            if (p != null) {
                p.destroy();
            }
        }
        if (data.length < 16) {
            throw new IllegalStateException("raw screencap data invalid");
        }
        ByteBuffer header = ByteBuffer.wrap(data, 0, 16).order(ByteOrder.LITTLE_ENDIAN);
        int w = header.getInt();
        int h = header.getInt();
        int format = header.getInt();
        header.getInt();
        long expected = 16L + (long) w * h * 4L;
        if (w <= 0 || h <= 0 || format != 1 || data.length < expected) {
            throw new IllegalStateException("raw screencap header invalid " + w + "x" + h + " fmt=" + format);
        }
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(data, 16, w * h * 4));
        return bitmap;
    }
}
