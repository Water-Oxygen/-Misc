package com.hooksysui.statustweak;

import android.content.Context;
import android.content.SharedPreferences;

import de.robv.android.xposed.XSharedPreferences;

/**
 * 配置读取封装。
 *
 * <p>模块的设置界面与 SystemUI 是两个不同进程：
 * <ul>
 *     <li>设置进程：用普通 {@link SharedPreferences} 读写；</li>
 *     <li>SystemUI 进程：用 {@link XSharedPreferences} 只读（LSPosed 已处理 SELinux 读取权限）。</li>
 * </ul>
 * XSharedPreferences.reload() 内部会比对文件 mtime，只有变化时才会重新解析，
 * 因此放在高频 getter 中调用开销很小，且能保证改配置后无需重启 SystemUI 即可生效。
 */
public final class Prefs {

    private final SharedPreferences local;
    private final XSharedPreferences remote;

    /** 设置界面进程使用 */
    public Prefs(Context context) {
        this.local = context.getSharedPreferences(Constant.PREF_NAME, Context.MODE_PRIVATE);
        this.remote = null;
    }

    /** SystemUI 进程使用（hooksysui） */
    public Prefs(boolean fromSystemUi) {
        this.local = null;
        this.remote = new XSharedPreferences(Constant.APPLICATION_ID, Constant.PREF_NAME);
    }

    private boolean getBoolean(String key, boolean def) {
        if (local != null) {
            return local.getBoolean(key, def);
        }
        remote.reload();
        return remote.getBoolean(key, def);
    }

    private int getInt(String key, int def) {
        if (local != null) {
            return local.getInt(key, def);
        }
        remote.reload();
        return remote.getInt(key, def);
    }

    private String getString(String key, String def) {
        if (local != null) {
            return local.getString(key, def);
        }
        remote.reload();
        return remote.getString(key, def);
    }

    // ---------- 边距（单位 dp） ----------
    public boolean paddingEnabled() {
        return getBoolean(Constant.KEY_PADDING_ENABLE, false);
    }

    public int leftPadding() {
        return getInt(Constant.KEY_PADDING_LEFT, 0);
    }

    public int rightPadding() {
        return getInt(Constant.KEY_PADDING_RIGHT, 0);
    }

    public int topPadding() {
        return getInt(Constant.KEY_PADDING_TOP, 0);
    }

    public int bottomPadding() {
        return getInt(Constant.KEY_PADDING_BOTTOM, 0);
    }

    // ---------- 状态栏高度（单位 dp） ----------
    public boolean heightEnabled() {
        return getBoolean(Constant.KEY_HEIGHT_ENABLE, false);
    }

    public int heightDp() {
        return getInt(Constant.KEY_HEIGHT_DP, 28);
    }

    // ---------- 图标显隐 ----------
    public boolean iconEnabled() {
        return getBoolean(Constant.KEY_ICON_ENABLE, false);
    }

    /** 0 = 黑名单，1 = 白名单 */
    public int iconMode() {
        return getInt(Constant.KEY_ICON_MODE, 0);
    }

    public String iconHideList() {
        return getString(Constant.KEY_ICON_HIDE_LIST, "");
    }

    public String iconShowList() {
        return getString(Constant.KEY_ICON_SHOW_LIST, "");
    }

    /** 判断逗号分隔列表中是否包含某个 slot（忽略大小写与空格） */
    public static boolean containsSlot(String list, String slot) {
        if (list == null || slot == null || list.isEmpty()) {
            return false;
        }
        for (String item : list.split(",")) {
            if (item.trim().equalsIgnoreCase(slot)) {
                return true;
            }
        }
        return false;
    }
}
