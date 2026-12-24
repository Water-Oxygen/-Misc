#!/system/bin/sh
# 卸载时停止后台调度并释放唤醒锁
MODDIR=${0%/*}

if [ -f "$MODDIR/.scheduler.lock/pid" ]; then
  kill "$(cat "$MODDIR/.scheduler.lock/pid" 2>/dev/null)" 2>/dev/null
fi
echo auto_reboot_2days > /sys/power/wake_unlock 2>/dev/null
rm -rf "$MODDIR/.scheduler.lock" 2>/dev/null
