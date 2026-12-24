# AutoRebootScheduler

Magisk 定时重启模块，默认**每周一、三、五、日凌晨 03:30**自动重启设备（适配 Android 11 / crDroid）。

成品 zip：`artifacts/AutoRebootScheduler-v1.1.zip`，也可在 Releases 下载。

## 安装
1. Magisk App → 模块 → 从本地安装 → 选择 `AutoRebootScheduler-v1.1.zip`
2. 重启一次设备以启动调度服务
3. 安装当天不会触发，从下一个符合条件的日期开始

## 自定义计划
编辑 `/data/adb/modules/auto_reboot_2days/config`（保存后最多 1 分钟生效，无需重启手机）：

```sh
REBOOT_WEEKDAYS=1,3,5,7   # 1=周一 ... 7=周日，逗号分隔
REBOOT_HOUR=3             # 0-23
REBOOT_MINUTE=30          # 0-59
```

## 实现说明
- `service.sh`：Magisk late_start 阶段启动常驻调度进程 `reboot_scheduler.sh`
- `reboot_scheduler.sh`：按本地时区换算日历日与星期，每 60 秒检查一次；到点执行 `reboot`（失败回退 `setprop sys.powerctl reboot`）
- 单次实例锁、5 分钟调度容差、错过自动顺延、同一天防重复、重启窗口临时 partial wakelock
- `action.sh`：Magisk App 模块「操作」按钮，显示当前计划、运行状态与最近日志
- `uninstall.sh`：卸载时停止后台进程并释放唤醒锁

日志：`/data/adb/modules/auto_reboot_2days/scheduler.log`

## 注意
若计划时刻设备关机，或深度休眠且长时间无任何唤醒源导致后台进程被 Doze 冻结，会跳过本次并顺延到下个计划日。
