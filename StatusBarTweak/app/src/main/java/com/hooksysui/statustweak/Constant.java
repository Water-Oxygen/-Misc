package com.hooksysui.statustweak;

/**
 * 全局常量：SharedPreferences 键名 + Android 9 AOSP 状态栏图标槽位清单。
 */
public final class Constant {

    private Constant() {
    }

    public static final String APPLICATION_ID = "com.hooksysui.statustweak";
    public static final String PREF_NAME = "statusbar_tweak";

    // 边距
    public static final String KEY_PADDING_ENABLE = "padding_enable";
    public static final String KEY_PADDING_LEFT = "padding_left";
    public static final String KEY_PADDING_RIGHT = "padding_right";
    public static final String KEY_PADDING_TOP = "padding_top";
    public static final String KEY_PADDING_BOTTOM = "padding_bottom";

    // 状态栏高度
    public static final String KEY_HEIGHT_ENABLE = "height_enable";
    public static final String KEY_HEIGHT_DP = "height_dp";

    // 图标显隐
    public static final String KEY_ICON_ENABLE = "icon_enable";
    /** 0 = 黑名单（隐藏勾选的），1 = 白名单（只显示勾选的） */
    public static final String KEY_ICON_MODE = "icon_mode";
    public static final String KEY_ICON_HIDE_LIST = "icon_hide_list";
    public static final String KEY_ICON_SHOW_LIST = "icon_show_list";

    /**
     * Android 9 (AOSP) status_bar_icon_order 中常见槽位名。
     * 不同设备若定制过 config.xml，可在设置界面用自定义输入框补充。
     */
    public static final String[] COMMON_SLOTS = {
            "wifi",
            "mobile",
            "gps",
            "bluetooth",
            "alarm",
            "volume",
            "battery",
            "networkTraffic",
            "su",
            "rotation",
            "headset",
            "cast",
            "carrierText",
            "hotspot",
            "vibration",
            "ime",
            "managedProfile",
            "nfc",
            "privacy",
            "location",
            "microphone",
            "camera",
            "clock",
            "notification",
            "data",
            "ringer"
    };
}
