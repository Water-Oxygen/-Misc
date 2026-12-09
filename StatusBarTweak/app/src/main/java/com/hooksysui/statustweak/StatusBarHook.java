package com.hooksysui.statustweak;

import android.content.res.Resources;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.View;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * SystemUI Hook 核心（针对类原生 Android 9 / AOSP Pie 的 hooksysui 方式）。
 *
 * <p>功能对应 AOSP9 的具体 hook 点：
 * <ul>
 *     <li>左右/上下边距 → View.setPadding / setPaddingRelative，拦截 PhoneStatusBarView；</li>
 *     <li>状态栏高度 → Resources.getDimensionPixelSize / getDimensionPixelOffset，
 *         改写 status_bar_height 系列 dimen；</li>
 *     <li>图标显隐 → StatusBarIconControllerImpl.setIcon / setIconVisibility，
 *         另在 makeStatusBarView() 后处理非 slot 的 clock / battery 视图。</li>
 * </ul>
 *
 * <p>每个 hook 都单独 try-catch，保证某一处不命中不会导致 SystemUI 崩溃。
 */
public final class StatusBarHook {

    private static final String TAG = "StatusBarTweak";

    private static final String STATUS_BAR_VIEW_CLASS =
            "com.android.systemui.statusbar.phone.PhoneStatusBarView";
    private static final String ICON_CONTROLLER_CLASS =
            "com.android.systemui.statusbar.phone.StatusBarIconControllerImpl";
    private static final String STATUS_BAR_ICON_CLASS =
            "com.android.systemui.statusbar.phone.StatusBarIcon";
    private static final String STATUS_BAR_CLASS =
            "com.android.systemui.statusbar.phone.StatusBar";

    private static Prefs prefs;
    private static Class<?> statusBarViewClass;

    /** 资源 id → 条目名缓存，避免每次 getDimensionPixelSize 都反射查名字 */
    private static final SparseArray<String> RES_NAME_CACHE = new SparseArray<>();
    private static final Object RES_CACHE_LOCK = new Object();

    private StatusBarHook() {
    }

    public static void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        prefs = new Prefs(true);

        hookPadding(lpparam.classLoader);
        hookStatusBarHeight(lpparam.classLoader);
        hookIcons(lpparam.classLoader);
        hookStatusBarView(lpparam.classLoader);

        XposedBridge.log(TAG + ": hooks installed for com.android.systemui (AOSP 9)");
    }

    // ------------------------------------------------------------------
    // 一、左右 / 上下边距
    // ------------------------------------------------------------------

    private static void hookPadding(ClassLoader cl) {
        try {
            statusBarViewClass = XposedHelpers.findClass(STATUS_BAR_VIEW_CLASS, cl);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": PhoneStatusBarView 未找到: " + t);
            statusBarViewClass = null;
        }

        // setPadding(left, top, right, bottom)
        try {
            XposedHelpers.findAndHookMethod(View.class, "setPadding",
                    int.class, int.class, int.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                            if (!prefs.paddingEnabled()) {
                                return;
                            }
                            View v = (View) p.thisObject;
                            if (!isStatusBarView(v)) {
                                return;
                            }
                            Resources r = v.getResources();
                            p.args[0] = dp2px(r, prefs.leftPadding());
                            p.args[1] = dp2px(r, prefs.topPadding());
                            p.args[2] = dp2px(r, prefs.rightPadding());
                            p.args[3] = dp2px(r, prefs.bottomPadding());
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook View.setPadding 失败: " + t);
        }

        // setPaddingRelative(start, top, end, bottom)：RTL 下 start/end 与 left/right 相反
        try {
            XposedHelpers.findAndHookMethod(View.class, "setPaddingRelative",
                    int.class, int.class, int.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                            if (!prefs.paddingEnabled()) {
                                return;
                            }
                            View v = (View) p.thisObject;
                            if (!isStatusBarView(v)) {
                                return;
                            }
                            Resources r = v.getResources();
                            boolean rtl = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                            p.args[0] = dp2px(r, rtl ? prefs.rightPadding() : prefs.leftPadding());
                            p.args[1] = dp2px(r, prefs.topPadding());
                            p.args[2] = dp2px(r, rtl ? prefs.leftPadding() : prefs.rightPadding());
                            p.args[3] = dp2px(r, prefs.bottomPadding());
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook View.setPaddingRelative 失败: " + t);
        }
    }

    private static boolean isStatusBarView(Object obj) {
        if (obj == null) {
            return false;
        }
        if (statusBarViewClass != null && statusBarViewClass.isInstance(obj)) {
            return true;
        }
        return obj.getClass().getName().contains("PhoneStatusBarView");
    }

    private static void applyPadding(View v) {
        if (v == null || !prefs.paddingEnabled()) {
            return;
        }
        Resources r = v.getResources();
        v.setPadding(
                dp2px(r, prefs.leftPadding()),
                dp2px(r, prefs.topPadding()),
                dp2px(r, prefs.rightPadding()),
                dp2px(r, prefs.bottomPadding()));
    }

    // ------------------------------------------------------------------
    // 二、状态栏高度（上下长度）
    // ------------------------------------------------------------------

    private static void hookStatusBarHeight(ClassLoader cl) {
        hookDimensionMethod("getDimensionPixelSize");
        hookDimensionMethod("getDimensionPixelOffset");
    }

    private static void hookDimensionMethod(String methodName) {
        try {
            XposedHelpers.findAndHookMethod(Resources.class, methodName,
                    int.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                            if (!prefs.heightEnabled()) {
                                return;
                            }
                            int id = (Integer) p.args[0];
                            String name = resolveEntryName((Resources) p.thisObject, id);
                            if (name == null) {
                                return;
                            }
                            if ("status_bar_height".equals(name)
                                    || name.startsWith("status_bar_height_")) {
                                p.setResult(dp2px((Resources) p.thisObject, prefs.heightDp()));
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook Resources." + methodName + " 失败: " + t);
        }
    }

    private static String resolveEntryName(Resources res, int id) {
        synchronized (RES_CACHE_LOCK) {
            String cached = RES_NAME_CACHE.get(id);
            if (cached != null) {
                return cached.isEmpty() ? null : cached;
            }
            String name;
            try {
                name = res.getResourceEntryName(id);
            } catch (Throwable t) {
                name = "";
            }
            RES_NAME_CACHE.put(id, name);
            return name.isEmpty() ? null : name;
        }
    }

    // ------------------------------------------------------------------
    // 三、图标显隐（slot 体系 + 非 slot 视图）
    // ------------------------------------------------------------------

    private static void hookIcons(ClassLoader cl) {
        final Class<?> controller;
        try {
            controller = XposedHelpers.findClass(ICON_CONTROLLER_CLASS, cl);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": StatusBarIconControllerImpl 未找到: " + t);
            return;
        }

        // 1) setIconVisibility(String, boolean)：强制改写可见性
        try {
            XposedHelpers.findAndHookMethod(controller, "setIconVisibility",
                    String.class, boolean.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                            if (!prefs.iconEnabled()) {
                                return;
                            }
                            String slot = (String) p.args[0];
                            if (shouldHide(slot)) {
                                p.args[1] = false;
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook setIconVisibility 失败: " + t);
        }

        // 2) setIcon(String, StatusBarIcon)：直接跳过，阻止图标视图被添加
        try {
            Class<?> iconClass = XposedHelpers.findClass(STATUS_BAR_ICON_CLASS, cl);
            XposedHelpers.findAndHookMethod(controller, "setIcon",
                    String.class, iconClass, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                            if (!prefs.iconEnabled()) {
                                return;
                            }
                            String slot = (String) p.args[0];
                            if (shouldHide(slot)) {
                                p.setResult(null);
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook setIcon 失败: " + t);
        }
    }

    /** 黑名单命中，或白名单未命中时隐藏 */
    private static boolean shouldHide(String slot) {
        if (slot == null || slot.isEmpty()) {
            return false;
        }
        if (prefs.iconMode() == 1) {
            String show = prefs.iconShowList();
            if (show == null || show.trim().isEmpty()) {
                return false; // 白名单为空时不隐藏任何图标，避免误伤
            }
            return !Prefs.containsSlot(show, slot);
        }
        return Prefs.containsSlot(prefs.iconHideList(), slot);
    }

    /**
     * makeStatusBarView() 返回后：
     * 1. 立即应用一次边距（双保险）；
     * 2. 隐藏不在 slot 体系内的 clock / battery 视图。
     */
    private static void hookStatusBarView(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(STATUS_BAR_CLASS, cl, "makeStatusBarView",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                            Object result = p.getResult();
                            if (!(result instanceof View)) {
                                return;
                            }
                            View statusBarView = (View) result;
                            applyPadding(statusBarView);

                            if (!prefs.iconEnabled()) {
                                return;
                            }
                            hideById(statusBarView, "clock", "clock");
                            hideById(statusBarView, "battery", "battery", "battery_meter");
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook makeStatusBarView 失败: " + t);
        }
    }

    private static void hideById(View root, String slot, String... idNames) {
        if (!shouldHide(slot)) {
            return;
        }
        Resources r = root.getResources();
        for (String idName : idNames) {
            int id = r.getIdentifier(idName, "id", "com.android.systemui");
            if (id == 0) {
                continue;
            }
            View target = root.findViewById(id);
            if (target != null) {
                target.setVisibility(View.GONE);
                break;
            }
        }
    }

    private static int dp2px(Resources r, int dp) {
        int value = Math.max(dp, 0);
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, r.getDisplayMetrics()));
    }
}
