package com.screenmind.focuscloak;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class FocusCloak implements IXposedHookLoadPackage {
    private static final String TAG = "FocusCloak";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        String pkg = lpparam.packageName;
        if (pkg == null || lpparam.processName == null) return;
        if (!pkg.equals(lpparam.processName)) return;
        if (!pkg.equals("com.example.mockexam") && !pkg.equals("com.chaoxing.mobile")) return;

        XposedBridge.log(TAG + ": loading hooks for " + pkg);

        // ViewRootImpl.windowFocusChanged(false) is the entry point that makes
        // Activity.onWindowFocusChanged(false) and view focus callbacks fire.
        try {
            XposedHelpers.findAndHookMethod("android.view.ViewRootImpl", lpparam.classLoader,
                    "windowFocusChanged", boolean.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.args.length > 0 && Boolean.FALSE.equals(param.args[0])) {
                                param.args[0] = true;
                                XposedBridge.log(TAG + ": forced focus=true in " + pkg);
                            }
                        }
                    });
            XposedBridge.log(TAG + ": focus hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": focus hook FAILED: " + t);
        }

        // Activity.performStop(boolean, String) calls onStop(); skip it so the
        // target does not see a background transition from Home/Recents.
        try {
            XposedHelpers.findAndHookMethod("android.app.Activity", lpparam.classLoader,
                    "performStop", boolean.class, String.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            param.setResult(null);
                            XposedBridge.log(TAG + ": performStop skipped in " + pkg);
                        }
                    });
            XposedBridge.log(TAG + ": stop hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": stop hook FAILED: " + t);
        }
    }
}
