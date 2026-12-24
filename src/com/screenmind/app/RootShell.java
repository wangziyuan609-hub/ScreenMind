package com.screenmind.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

final class RootShell {
    static final String RESTORE_CMD =
            "settings delete global hidden_api_policy; " +
            "settings delete global hidden_api_policy_p_apps; " +
            "settings delete global hidden_api_policy_pre_p_apps";
    static final String POLICY_CMD =
            "settings put global hidden_api_policy 1; " +
            "settings put global hidden_api_policy_p_apps 1; " +
            "settings put global hidden_api_policy_pre_p_apps 1";

    private RootShell() {
    }

    static Process open(String command) throws IOException {
        return Runtime.getRuntime().exec(new String[]{"/system/bin/su", "-c", command});
    }

    static final class Result {
        int code;
        String output;
    }

    static Result run(String command, long timeoutMs) {
        Result result = new Result();
        Process process = null;
        try {
            process = open(command);
            final Process p = process;
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final ByteArrayOutputStream err = new ByteArrayOutputStream();
            Thread t1 = new Thread(() -> drain(p.getInputStream(), out));
            Thread t2 = new Thread(() -> drain(p.getErrorStream(), err));
            t1.start();
            t2.start();
            boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroy();
                result.code = -1;
            } else {
                result.code = process.exitValue();
            }
            t1.join(500);
            t2.join(500);
            result.output = new String(out.toByteArray(), StandardCharsets.UTF_8)
                    + new String(err.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            result.code = -1;
            result.output = String.valueOf(t);
            if (process != null) {
                process.destroy();
            }
        }
        return result;
    }

    private static void drain(InputStream in, ByteArrayOutputStream out) {
        byte[] buf = new byte[4096];
        try {
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } catch (Throwable ignored) {
        }
    }
}
