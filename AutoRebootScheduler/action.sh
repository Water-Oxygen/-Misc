#!/system/bin/sh
# 在 Magisk App 中点击模块「操作」按钮时显示当前计划与最近日志
MODDIR=${0%/*}
CONFIG="$MODDIR/config"
LOG="$MODDIR/scheduler.log"

get_cfg() {
  grep -m1 "^$1=" "$CONFIG" 2>/dev/null | cut -d= -f2- | tr -d ' \r'
}

echo "=== 定时重启计划 ==="
echo "星期：$(get_cfg REBOOT_WEEKDAYS) (1=周一 ... 7=周日)"
echo "时间：$(get_cfg REBOOT_HOUR):$(get_cfg REBOOT_MINUTE)"
echo "配置文件：$CONFIG"
echo ""
echo "=== 调度器状态 ==="
if [ -f "$MODDIR/.scheduler.lock/pid" ]; then
  pid=$(cat "$MODDIR/.scheduler.lock/pid" 2>/dev/null)
  if kill -0 "$pid" 2>/dev/null; then
    echo "运行中 (PID $pid)"
  else
    echo "未运行（请重启设备后生效）"
  fi
else
  echo "未运行（请重启设备后生效）"
fi
echo ""
echo "=== 最近日志 ==="
if [ -f "$LOG" ]; then
  tail -n 10 "$LOG"
else
  echo "暂无日志"
fi
