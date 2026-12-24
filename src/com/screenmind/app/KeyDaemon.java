package com.screenmind.app;

import android.system.Os;
import android.system.OsConstants;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class KeyDaemon {
    private static final int EVIOCGRAB = 0x40044590;
    private static final int KEY_VOLUMEUP = 115;
    private static final int KEY_VOLUMEDOWN = 114;
    private static boolean nativeReady;

    private static native int nativeGrab(FileDescriptor fd, int cmd, int arg);

    public static void main(String[] args) {
        try {
            if (args != null && args.length > 0) {
                try {
                    System.load(args[0]);
                    nativeReady = true;
                    System.out.println("NATIVE_LOADED " + args[0]);
                } catch (Throwable loadError) {
                    System.out.println("NATIVE_LOAD_ERR " + loadError);
                }
            }
            System.out.println("KEYDAEMON_START");
            System.out.println("PID " + android.os.Process.myPid());
            String upPath = findDevice("KEY_VOLUMEUP", "pmic_resin");
            String downPath = findDevice("KEY_VOLUMEDOWN", "gpio-keys");
            if (upPath == null) upPath = "/dev/input/event3";
            if (downPath == null) downPath = "/dev/input/event0";
            System.out.println("EVENT_UP=" + upPath + " EVENT_DOWN=" + downPath);
            final FileDescriptor up = Os.open(upPath, OsConstants.O_RDONLY, 0);
            final FileDescriptor down = Os.open(downPath, OsConstants.O_RDONLY, 0);
            int rcUp;
            int rcDown;
            if (nativeReady) {
                rcUp = nativeGrab(up, EVIOCGRAB, 1);
                rcDown = nativeGrab(down, EVIOCGRAB, 1);
            } else {
                // This legacy two-argument ioctl passes 0 to the kernel, which
                // is a release, not a grab. It is kept only as a last resort.
                Method ioctlInt = Class.forName("android.system.Os")
                        .getMethod("ioctlInt", FileDescriptor.class, int.class);
                Object legacyUp = ioctlInt.invoke(null, up, EVIOCGRAB);
                Object legacyDown = ioctlInt.invoke(null, down, EVIOCGRAB);
                rcUp = legacyUp instanceof Integer ? (Integer) legacyUp : -1000;
                rcDown = legacyDown instanceof Integer ? (Integer) legacyDown : -1000;
            }
            System.out.println("GRAB_UP=" + rcUp + " GRAB_DOWN=" + rcDown);

            Thread t1 = new Thread(() -> readLoop(up, "UPDEV"));
            Thread t2 = new Thread(() -> readLoop(down, "DOWNDEV"));
            t1.start();
            t2.start();

            Thread t3 = new Thread(() -> {
                try {
                    byte[] b = new byte[16];
                    int n;
                    while ((n = System.in.read(b)) > 0) {
                        for (int i = 0; i < n; i++) {
                            if (b[i] == 'q' || b[i] == 'Q') {
                                System.exit(0);
                            }
                        }
                    }
                    System.exit(0);
                } catch (Throwable t) {
                    System.exit(0);
                }
            });
            t3.setDaemon(true);
            t3.start();

            System.out.println("READY");
            System.out.flush();
            t1.join();
            t2.join();
        } catch (Throwable t) {
            System.out.println("ERR " + t);
            System.out.flush();
            System.exit(1);
        }
    }

    private static String findDevice(String keyName, String preferred) {
        Process p = null;
        BufferedReader r = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"/system/bin/getevent", "-lp"});
            r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            String path = null;
            String name = null;
            String fallback = null;
            while ((line = r.readLine()) != null) {
                if (line.contains("add device")) {
                    int i = line.indexOf("/dev/input/");
                    path = i >= 0 ? line.substring(i).trim() : null;
                    name = null;
                } else if (line.contains("name:")) {
                    int i = line.indexOf("name:");
                    name = line.substring(i + 5).replace("\"", "").trim();
                } else if (path != null && line.contains(keyName)) {
                    if (name != null && (name.contains("uinput") || name.contains("Button Jack") || name.contains("Headset"))) {
                        continue;
                    }
                    if (preferred != null && name != null && name.contains(preferred)) {
                        r.close();
                        p.waitFor();
                        return path;
                    }
                    if (fallback == null) {
                        fallback = path;
                    }
                }
            }
            r.close();
            p.waitFor();
            return fallback;
        } catch (Throwable t) {
            System.out.println("FIND_ERR " + keyName + " " + t);
            System.out.flush();
            try {
                if (r != null) r.close();
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    private static void wake(String action) {
        try {
            Runtime.getRuntime().exec(new String[]{
                    "/system/bin/am", "start-foreground-service",
                    "-n", "com.screenmind.app/.AssistantService",
                    "-a", "com.screenmind.app." + action
            }).waitFor();
        } catch (Throwable t) {
            System.out.println("WAKE_ERR " + action + " " + t);
            System.out.flush();
        }
    }

    private static void readLoop(FileDescriptor fd, String label) {
        byte[] buf = new byte[24];
        try {
            while (true) {
                int n = Os.read(fd, buf, 0, 24);
                if (n != 24) {
                    continue;
                }
                ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.nativeOrder());
                bb.position(16);
                int type = bb.getShort() & 0xffff;
                int code = bb.getShort() & 0xffff;
                int value = bb.getInt();
                if (type == 1 && value == 1) {
                    if (code == KEY_VOLUMEUP) {
                        System.out.println("UP");
                        System.out.flush();
                        wake("ACTION_SHOW");
                    } else if (code == KEY_VOLUMEDOWN) {
                        System.out.println("DOWN");
                        System.out.flush();
                        wake("ACTION_HIDE");
                    }
                }
            }
        } catch (Throwable t) {
            System.out.println("READ_ERR " + label + " " + t);
            System.out.flush();
        }
    }
}
