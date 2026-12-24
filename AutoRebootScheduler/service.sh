#!/system/bin/sh
# Magisk late_start service：开机后启动常驻调度进程
MODDIR=${0%/*}

[ -f "$MODDIR/disable" ] && exit 0

nohup sh "$MODDIR/reboot_scheduler.sh" </dev/null >/dev/null 2>&1 &
