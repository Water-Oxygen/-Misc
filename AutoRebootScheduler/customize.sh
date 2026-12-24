#!/system/bin/sh
# 安装阶段由 update-binary source 执行

ui_print "- 设置脚本权限"
chmod 0755 "$MODPATH"/*.sh 2>/dev/null

# 默认配置（已有星期配置则不覆盖；从每两天旧版升级时自动替换为星期配置）
if [ ! -f "$MODPATH/config" ] || ! grep -q '^REBOOT_WEEKDAYS=' "$MODPATH/config" 2>/dev/null; then
  cat > "$MODPATH/config" <<'EOF'
# 每周哪几天重启，逗号分隔：1=周一 2=周二 3=周三 4=周四 5=周五 6=周六 7=周日
REBOOT_WEEKDAYS=1,3,5,7
# 重启的小时（0-23）
REBOOT_HOUR=3
# 重启的分钟（0-59）
REBOOT_MINUTE=30
EOF
fi

# 写入上次重启基准日（本地日历日），避免安装当天重复触发
if [ ! -f "$MODPATH/last_reboot" ]; then
  tz=$(date +%z 2>/dev/null)
  case "$tz" in
    [+-][0-9][0-9][0-9][0-9])
      s=${tz%????}; d=${tz#?}; h=${d%??}; m=${d#??}
      h=${h#0}; m=${m#0}
      off=$((h * 3600 + m * 60))
      [ "$s" = "-" ] && off=$(( -off ))
      ;;
    *) off=28800 ;;
  esac
  echo $(( ( $(date +%s) + off ) / 86400 )) > "$MODPATH/last_reboot" 2>/dev/null
fi

ui_print "- 计划：每周一、三、五、日 03:30 自动重启"
ui_print "- 刷入后需重启一次以启动调度服务"
ui_print "- 可编辑 /data/adb/modules/auto_reboot_2days/config 修改计划"
