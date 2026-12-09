package com.hooksysui.statustweak;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 模块设置界面：调整边距、状态栏高度、图标显隐。
 * 配置写入 SharedPreferences，并在保存后设为全局可读，供 SystemUI 进程中的 XSharedPreferences 读取。
 */
public class SettingsActivity extends Activity {

    private static final String TAG = "StatusBarTweak";

    private Prefs prefs;

    private CheckBox cbPadding;
    private CheckBox cbHeight;
    private CheckBox cbIcon;
    private EditText etLeft;
    private EditText etRight;
    private EditText etTop;
    private EditText etBottom;
    private EditText etHeight;
    private EditText etCustom;
    private RadioGroup rgMode;
    private RadioButton rbWhite;
    private LinearLayout slotsContainer;

    private final List<CheckBox> slotBoxes = new ArrayList<>();
    private final Set<String> commonSlots = new LinkedHashSet<>(Arrays.asList(Constant.COMMON_SLOTS));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        prefs = new Prefs(this);

        cbPadding = findViewById(R.id.cbPaddingEnable);
        cbHeight = findViewById(R.id.cbHeightEnable);
        cbIcon = findViewById(R.id.cbIconEnable);
        etLeft = findViewById(R.id.etLeft);
        etRight = findViewById(R.id.etRight);
        etTop = findViewById(R.id.etTop);
        etBottom = findViewById(R.id.etBottom);
        etHeight = findViewById(R.id.etHeight);
        etCustom = findViewById(R.id.etCustomSlots);
        rgMode = findViewById(R.id.rgIconMode);
        rbWhite = findViewById(R.id.rbWhite);
        slotsContainer = findViewById(R.id.iconSlotsContainer);

        for (String slot : Constant.COMMON_SLOTS) {
            CheckBox cb = new CheckBox(this);
            cb.setText(slot);
            slotsContainer.addView(cb);
            slotBoxes.add(cb);
        }

        loadPrefs();

        rgMode.setOnCheckedChangeListener((group, checkedId) -> loadIconSelection());
        findViewById(R.id.btnSave).setOnClickListener(v -> save());
        findViewById(R.id.btnRestart).setOnClickListener(v -> restartSystemUI());
    }

    private void loadPrefs() {
        cbPadding.setChecked(prefs.paddingEnabled());
        etLeft.setText(String.valueOf(prefs.leftPadding()));
        etRight.setText(String.valueOf(prefs.rightPadding()));
        etTop.setText(String.valueOf(prefs.topPadding()));
        etBottom.setText(String.valueOf(prefs.bottomPadding()));

        cbHeight.setChecked(prefs.heightEnabled());
        etHeight.setText(String.valueOf(prefs.heightDp()));

        cbIcon.setChecked(prefs.iconEnabled());
        rgMode.check(prefs.iconMode() == 1 ? R.id.rbWhite : R.id.rbBlack);
        loadIconSelection();
    }

    /** 按当前模式（黑/白名单）回填勾选列表与自定义输入框 */
    private void loadIconSelection() {
        Set<String> selected = parseSet(isWhiteMode() ? prefs.iconShowList() : prefs.iconHideList());
        for (int i = 0; i < slotBoxes.size(); i++) {
            slotBoxes.get(i).setChecked(selected.contains(Constant.COMMON_SLOTS[i]));
        }
        List<String> custom = new ArrayList<>();
        for (String s : selected) {
            if (!commonSlots.contains(s)) {
                custom.add(s);
            }
        }
        etCustom.setText(String.join(",", custom));
    }

    private void save() {
        SharedPreferences.Editor e = getSharedPreferences(Constant.PREF_NAME, MODE_PRIVATE).edit();

        e.putBoolean(Constant.KEY_PADDING_ENABLE, cbPadding.isChecked());
        e.putInt(Constant.KEY_PADDING_LEFT, intOf(etLeft, 0));
        e.putInt(Constant.KEY_PADDING_RIGHT, intOf(etRight, 0));
        e.putInt(Constant.KEY_PADDING_TOP, intOf(etTop, 0));
        e.putInt(Constant.KEY_PADDING_BOTTOM, intOf(etBottom, 0));

        e.putBoolean(Constant.KEY_HEIGHT_ENABLE, cbHeight.isChecked());
        e.putInt(Constant.KEY_HEIGHT_DP, intOf(etHeight, 28));

        e.putBoolean(Constant.KEY_ICON_ENABLE, cbIcon.isChecked());
        int mode = isWhiteMode() ? 1 : 0;
        e.putInt(Constant.KEY_ICON_MODE, mode);

        Set<String> selected = new LinkedHashSet<>();
        for (int i = 0; i < slotBoxes.size(); i++) {
            if (slotBoxes.get(i).isChecked()) {
                selected.add(Constant.COMMON_SLOTS[i]);
            }
        }
        selected.addAll(parseSet(etCustom.getText().toString()));
        String joined = String.join(",", selected);
        // 只更新当前模式的列表，另一个模式保留旧配置
        e.putString(mode == 1 ? Constant.KEY_ICON_SHOW_LIST : Constant.KEY_ICON_HIDE_LIST, joined);

        // commit 同步落盘，随后 chmod 供跨进程读取
        e.commit();
        makeWorldReadable();
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
    }

    /** 让 SystemUI 进程中的 XSharedPreferences 能读取本模块私有偏好 */
    private void makeWorldReadable() {
        try {
            File dir = new File(getFilesDir().getParent(), "shared_prefs");
            File prefFile = new File(dir, Constant.PREF_NAME + ".xml");
            if (prefFile.exists() && !prefFile.setReadable(true, false)) {
                Log.w(TAG, "chmod shared_prefs failed");
            }
        } catch (Throwable t) {
            Log.w(TAG, "makeWorldReadable: " + t);
        }
    }

    private void restartSystemUI() {
        try {
            Process p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c", "killall com.android.systemui"});
            int code = p.waitFor();
            Toast.makeText(this,
                    code == 0 ? R.string.restart_ok : R.string.need_root,
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, R.string.need_root, Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isWhiteMode() {
        return rbWhite.isChecked();
    }

    private static Set<String> parseSet(String value) {
        Set<String> set = new LinkedHashSet<>();
        if (value == null) {
            return set;
        }
        for (String item : value.split(",")) {
            String s = item.trim();
            if (!s.isEmpty()) {
                set.add(s);
            }
        }
        return set;
    }

    private static int intOf(EditText et, int def) {
        try {
            return Integer.parseInt(et.getText().toString().trim());
        } catch (Exception e) {
            return def;
        }
    }
}
