package com.screenmind.app;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class AssistantService extends Service {
    private static final String TAG = "ScreenMind";
    private static final String CHANNEL_ID = "screenmind_assistant";
    private static final int NOTIFICATION_ID = 1;

    public static final String ACTION_START = "com.screenmind.app.ACTION_START";
    public static final String ACTION_STOP = "com.screenmind.app.ACTION_STOP";
    public static final String ACTION_STATE = "com.screenmind.app.ACTION_STATE";
    public static final String ACTION_SHOW = "com.screenmind.app.ACTION_SHOW";
    public static final String ACTION_HIDE = "com.screenmind.app.ACTION_HIDE";

    private Handler mainHandler;
    private PanelController panel;
    private Process daemon;
    private Thread daemonThread;
    private volatile int daemonPid;
    private volatile boolean stopping;

    @Override
    public void onCreate() {
        super.onCreate();
        mainHandler = new Handler(Looper.getMainLooper());

        createChannel();
        Notification notification = buildNotification("屏幕助手已开启", "音量上开面板 · 音量下关面板");
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        panel = new PanelController(this);
        sendState("ready");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_STOP.equals(action)) {
                stopSelf();
                return START_NOT_STICKY;
            }
            if (ACTION_START.equals(action)) {
                sendState("ready");
            }
            if (ACTION_SHOW.equals(action)) {
                mainHandler.post(() -> {
                    if (!stopping && isUnlocked() && panel != null) {
                        panel.show();
                    }
                });
                return START_NOT_STICKY;
            }
            if (ACTION_HIDE.equals(action)) {
                mainHandler.post(() -> {
                    if (panel != null) {
                        panel.hide();
                    }
                });
                return START_NOT_STICKY;
            }
            if (!intent.getBooleanExtra("debug_no_daemon", false)) {
                startDaemon();
            }
            if (intent.getBooleanExtra("debug_no_skip", false) && panel != null) {
                panel.setSkipEnabled(false);
            }
            if (intent.getBooleanExtra("debug_show", false)) {
                mainHandler.postDelayed(() -> {
                    if (!stopping && isUnlocked() && panel != null) {
                        panel.show();
                    }
                }, 800);
            }
            if (intent.getBooleanExtra("debug_glass_view", false)) {
                mainHandler.postDelayed(() -> {
                    if (!stopping && panel != null) {
                        panel.releaseSkipForDebug();
                    }
                }, 1900);
            }
        } else {
            startDaemon();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private boolean isUnlocked() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        return km == null || !km.isKeyguardLocked();
    }

    private void startDaemon() {
        if (daemonThread != null && daemonThread.isAlive()) {
            return;
        }
        daemonThread = new Thread(() -> {
            try {
                String apk = getPackageCodePath();
                String quoted = "'" + apk.replace("'", "'\\''") + "'";
                String nativeLib = getApplicationInfo().nativeLibraryDir + "/libscreenmind_grab.so";
                String nativeQuoted = "'" + nativeLib.replace("'", "'\\''") + "'";
                String cmd = RootShell.RESTORE_CMD
                        + "; CLASSPATH=" + quoted
                        + " exec app_process /system/bin com.screenmind.app.KeyDaemon " + nativeQuoted;
                daemon = RootShell.open(cmd);
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(daemon.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    if ("UP".equals(line)) {
                        mainHandler.post(() -> {
                            if (!stopping && isUnlocked() && panel != null) {
                                panel.show();
                            }
                        });
                    } else if ("DOWN".equals(line)) {
                        mainHandler.post(() -> {
                            if (panel != null) {
                                panel.hide();
                            }
                        });
                    } else if (line.startsWith("PID ")) {
                        try {
                            daemonPid = Integer.parseInt(line.substring(4).trim());
                        } catch (Throwable ignored) {
                        }
                    } else if ("READY".equals(line)) {
                        Log.i(TAG, "key daemon ready");
                    } else if (line.startsWith("GRAB_")) {
                        Log.i(TAG, "key daemon " + line);
                    }
                }
            } catch (Throwable t) {
                Log.e(TAG, "key daemon failed", t);
            } finally {
                if (!stopping) {
                    Log.i(TAG, "key daemon lost; retrying");
                    mainHandler.postDelayed(() -> {
                        if (!stopping) {
                            startDaemon();
                        }
                    }, 1500);
                }
            }
        });
        daemonThread.start();
    }

    private void stopDaemon() {
        Process p = daemon;
        if (p != null) {
            try {
                p.getOutputStream().write("Q\n".getBytes(StandardCharsets.UTF_8));
                p.getOutputStream().flush();
                p.getOutputStream().close();
            } catch (Throwable ignored) {
            }
            try {
                p.destroy();
            } catch (Throwable ignored) {
            }
        }
        int pid = daemonPid;
        if (pid > 0) {
            try {
                RootShell.run("kill -9 " + pid, 2000);
            } catch (Throwable ignored) {
            }
        }
    }

    private void createChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "屏幕助手", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("屏幕助手后台服务");
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String title, String text) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, AssistantService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Action stopAction = new Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel, "关闭", stopPi).build();

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(stopAction)
                .build();
    }

    private void sendState(String state) {
        Intent intent = new Intent(ACTION_STATE);
        intent.setPackage(getPackageName());
        intent.putExtra("state", state);
        sendBroadcast(intent);
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Log.i(TAG, "task removed; stopping assistant and panel");
        stopping = true;
        if (panel != null) {
            panel.hide();
        }
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        stopping = true;
        Log.i(TAG, "assistant service stopping");
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
        if (panel != null) {
            panel.release();
            panel = null;
        }
        stopDaemon();
        stopForeground(true);
        sendState("stopped");
        super.onDestroy();
        android.os.Process.killProcess(android.os.Process.myPid());
    }
}
