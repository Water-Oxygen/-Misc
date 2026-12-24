#!/system/bin/sh
# 定时重启调度器（按星期）
# 默认每周一、三、五、日凌晨 03:30 重启；星期编号 1=周一 ... 7=周日
# 配置修改后无需重启，最多 1 分钟内生效

MODDIR=${0%/*}
CONFIG="$MODDIR/config"
STATE="$MODDIR/last_reboot"
LOG="$MODDIR/scheduler.log"
LOCKDIR="$MODDIR/.scheduler.lock"
WAKELOCK_NAME=auto_reboot_2days
wakelock_held=0
missed_logged_day=

cleanup() {
  rm -rf "$LOCKDIR" 2>/dev/null
  release_wakelock
}

release_wakelock() {
  if [ "$wakelock_held" = "1" ]; then
    echo "$WAKELOCK_NAME" > /sys/power/wake_unlock 2>/dev/null
    wakelock_held=0
  fi
}

log() {
  echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*" >> "$LOG" 2>/dev/null
  if [ -f "$LOG" ] && [ "$(wc -c < "$LOG" 2>/dev/null)" -gt 65536 ]; then
    tail -n 80 "$LOG" > "$LOG.tmp" 2>/dev/null && mv -f "$LOG.tmp" "$LOG" 2>/dev/null
  fi
}

# 返回本机时区相对 UTC 的偏移秒数；解析失败时兜底 UTC+8（中国标准时间）
get_tz_offset() {
  tz=$(date +%z 2>/dev/null)
  case "$tz" in
    [+-][0-9][0-9][0-9][0-9])
      sign=${tz%????}
      digits=${tz#?}
      hh=${digits%??}
      mm=${digits#??}
      hh=${hh#0}
      mm=${mm#0}
      off=$((hh * 3600 + mm * 60))
      [ "$sign" = "-" ] && off=$(( -off ))
      echo "$off"
      ;;
    *) echo 28800 ;;
  esac
}

# 星期数字转中文
week_cn() {
  case "$1" in
    1) echo 一 ;; 2) echo 二 ;; 3) echo 三 ;; 4) echo 四 ;;
    5) echo 五 ;; 6) echo 六 ;; 7) echo 日 ;;
  esac
}

# 安全读取配置项，非法值回退默认值
load_config() {
  cfg_days=
  cfg_hour=
  cfg_minute=
  if [ -f "$CONFIG" ]; then
    cfg_days=$(grep -m1 '^REBOOT_WEEKDAYS=' "$CONFIG" 2>/dev/null | cut -d= -f2- | tr -d ' \r')
    cfg_hour=$(grep -m1 '^REBOOT_HOUR=' "$CONFIG" 2>/dev/null | cut -d= -f2- | tr -d ' \r')
    cfg_minute=$(grep -m1 '^REBOOT_MINUTE=' "$CONFIG" 2>/dev/null | cut -d= -f2- | tr -d ' \r')
  fi
  case "$cfg_days" in ''|*[!0-9,]*) cfg_days=1,3,5,7 ;; esac
  case "$cfg_hour" in ''|*[!0-9]*) cfg_hour=3 ;; esac
  case "$cfg_minute" in ''|*[!0-9]*) cfg_minute=30 ;; esac
  [ "$cfg_hour" -le 23 ] || cfg_hour=3
  [ "$cfg_minute" -le 59 ] || cfg_minute=30
  REBOOT_WEEKDAYS=$cfg_days
  REBOOT_HOUR=$cfg_hour
  REBOOT_MINUTE=$cfg_minute
}

weekday_allowed() {
  case ",$REBOOT_WEEKDAYS," in
    *",$1,"*) return 0 ;;
  esac
  return 1
}

# 查找最近一次尚未执行的计划重启时刻（epoch 秒）；找不到则输出 0
# 参数：$1=now  $2=时区偏移  $3=今天(日历日)  $4=上次重启日(日历日)
next_target_epoch() {
  d=$3
  i=0
  while [ "$i" -lt 8 ]; do
    if [ "$d" -gt "$4" ]; then
      dow=$(( (d + 3) % 7 + 1 ))
      if weekday_allowed "$dow"; then
        cand=$(( d * 86400 + REBOOT_HOUR * 3600 + REBOOT_MINUTE * 60 - $2 ))
        # 允许 5 分钟内的调度延迟，仍视为本次计划
        if [ "$cand" -ge $(( $1 - 300 )) ]; then
          echo "$cand"
          return 0
        fi
      fi
    fi
    d=$((d + 1))
    i=$((i + 1))
  done
  echo 0
}

# 单实例锁：避免开机后重复启动多个调度进程
if ! mkdir "$LOCKDIR" 2>/dev/null; then
  if [ -f "$LOCKDIR/pid" ] && kill -0 "$(cat "$LOCKDIR/pid" 2>/dev/null)" 2>/dev/null; then
    exit 0
  fi
  rm -rf "$LOCKDIR" 2>/dev/null
  mkdir "$LOCKDIR" 2>/dev/null || exit 1
fi
echo $$ > "$LOCKDIR/pid" 2>/dev/null
trap cleanup EXIT INT TERM

# 降低被系统回收的概率（失败无影响）
echo -100 > /proc/self/oom_score_adj 2>/dev/null

# 等待系统启动完成，避免开机阶段触发重启
boot_wait=0
while [ "$(getprop sys.boot_completed 2>/dev/null)" != "1" ] && [ "$boot_wait" -lt 180 ]; do
  sleep 1
  boot_wait=$((boot_wait + 1))
done

load_config
log "调度器启动 (PID $$)，计划：周$REBOOT_WEEKDAYS $(printf '%02d:%02d' "$REBOOT_HOUR" "$REBOOT_MINUTE")"

while :; do
  load_config
  tzoff=$(get_tz_offset)
  now=$(date +%s)
  today=$(( (now + tzoff) / 86400 ))

  if [ ! -f "$STATE" ]; then
    echo "$today" > "$STATE" 2>/dev/null
  fi
  last_day=$(cat "$STATE" 2>/dev/null)
  case "$last_day" in ''|*[!0-9]*)
    last_day=$today
    echo "$today" > "$STATE" 2>/dev/null
    ;;
  esac

  target_epoch=$(next_target_epoch "$now" "$tzoff" "$today" "$last_day")
  if [ "$target_epoch" = "0" ]; then
    log "未找到有效计划日期，请检查 config 中的 REBOOT_WEEKDAYS"
    sleep 300
    continue
  fi

  target_day=$(( (target_epoch + tzoff) / 86400 ))
  target_dow=$(( (target_day + 3) % 7 + 1 ))
  today_dow=$(( (today + 3) % 7 + 1 ))
  if [ "$target_day" -gt "$today" ] && [ "$today" -gt "$last_day" ] &&
     weekday_allowed "$today_dow" && [ "$missed_logged_day" != "$today" ]; then
    log "已错过今天的计划时间，顺延至下个计划日"
    missed_logged_day=$today
  fi

  wait_sec=$((target_epoch - now))
  if [ "$wait_sec" -le 0 ]; then
    # 已进入计划时刻（容差 5 分钟内）
    log "触发计划重启：周$(week_cn "$target_dow") $(printf '%02d:%02d' "$REBOOT_HOUR" "$REBOOT_MINUTE")"
    echo "$today" > "$STATE" 2>/dev/null
    sync
    release_wakelock
    reboot >/dev/null 2>&1
    setprop sys.powerctl reboot >/dev/null 2>&1
    log "已发送重启命令，等待设备重启"
    sleep 120
    continue
  fi

  # 距目标 15 分钟内短暂持有 partial wakelock，减少低电耗模式造成的延迟
  if [ "$wait_sec" -le 900 ] && [ "$wakelock_held" = "0" ] && [ -w /sys/power/wake_lock ]; then
    if echo "$WAKELOCK_NAME" > /sys/power/wake_lock 2>/dev/null; then
      wakelock_held=1
      log "进入重启窗口，获取临时唤醒锁"
    fi
  fi

  if [ "$wait_sec" -gt 60 ]; then
    sleep 60
  else
    sleep "$wait_sec"
  fi
done
