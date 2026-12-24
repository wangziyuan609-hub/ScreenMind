package com.screenmind.app;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Cross-process setting for the floating panel background opacity.
 * Written by the UI process and read fresh by the assistant process every time
 * the panel opens. It deliberately does not use SharedPreferences: those caches
 * diverge between processes and service writes could overwrite the UI value.
 */
final class PanelSettings {
    private static final String FILE_NAME = "panel_transparency";
    static final int DEFAULT_TRANSPARENCY = 80;

    private PanelSettings() {
    }

    static int load(Context context, int fallback) {
        try (FileInputStream in = new FileInputStream(new File(context.getFilesDir(), FILE_NAME))) {
            byte[] data = new byte[8];
            int n = in.read(data);
            if (n <= 0) {
                return fallback;
            }
            int value = Integer.parseInt(new String(data, 0, n, StandardCharsets.UTF_8).trim());
            return Math.max(0, Math.min(100, value));
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    static void save(Context context, int value) {
        int clamped = Math.max(0, Math.min(100, value));
        File dir = context.getFilesDir();
        File target = new File(dir, FILE_NAME);
        File tmp = new File(dir, FILE_NAME + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(Integer.toString(clamped).getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (Throwable ignored) {
        }
        if (!tmp.renameTo(target)) {
            // Last-resort direct write; the old value is still better than no file.
            try (FileOutputStream out = new FileOutputStream(target)) {
                out.write(Integer.toString(clamped).getBytes(StandardCharsets.UTF_8));
            } catch (Throwable ignored) {
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }
}
