# 律衡 · Windows 服务化说明

## 一、四个服务

| 服务名 | 作用 | 端口 | 启动类型 | 依赖 |
|---|---|---|---|---|
| LVHENG_MYSQL | MySQL 8.0 数据库 | 3306 | 自动 | — |
| LVHENG_REDIS | Redis 缓存 | 6379 | 自动 | — |
| LVHENG_APP | 后端（Spring Boot jar，只听 127.0.0.1） | 18080 | 自动 | MySQL、Redis |
| LVHENG_WEB | 页面、`/health`、`/prod-api` | 8080 | 自动 | 后端 |

全部设为「自动」启动，并配置了失败自动重启（5s / 15s / 60s 三次退避）。
后端与网页面板用 [WinSW](https://github.com/winsw/winsw) 包装成标准 Windows 服务（单文件 exe，无需安装 .NET）。

## 二、安装（一次，需管理员）

双击 `D:\律衡\tools\service\安装服务-右键以管理员运行.cmd`，在弹出的 UAC 窗口点「是」。

脚本做的事：
1. 检查管理员权限、依赖文件是否齐全
2. 给 `mysql\data`、`logs`、`ruoyi-admin` 目录授予 SYSTEM 完全控制
3. 从 `%ProgramData%\Lvheng\db.ini` 或 `config\db.ini` 读数据库口令（示例见 `db.ini.example`。安装程序会在 ProgramData 生成本机口令）
4. 若 `LVHENG_MYSQL`、`LVHENG_REDIS`、`LVHENG_APP`、`LVHENG_WEB` 有正在运行的，先要求输入确认或带 `-Force`，否则直接退出，不拆正在跑的律衡
5. 优雅停掉手工启动的 MySQL/后端/前端（MySQL 走 `mysqladmin shutdown`，不硬杀），再卸载同名旧服务。没有在跑的服务时仍会重装
6. 装四个服务，设置自动启动与失败重启
7. 把 `HUOSHAN_API_KEY`（从用户环境变量读）注入后端服务环境——**服务以 SYSTEM 运行，不会继承当前用户的环境变量，必须显式注入**
8. 按依赖顺序启动，等 18080 与 8080 就绪后打印服务状态表。安装前会校正 `LVHENG_APP.xml`：若仍写着 8080 或没绑 127.0.0.1，脚本会改掉并打印改了什么。

## 三、日常

| 操作 | 命令 |
|---|---|
| 体检（不需要管理员） | 双击 `tools\service\status-services.ps1` 或 powershell 直接跑 |
| 重启后端 | `net stop LVHENG_APP && net start LVHENG_APP`（或 `Restart-Service LVHENG_APP`） |
| 卸载全部服务 | 双击 `卸载服务-右键以管理员运行.cmd`（**不删数据**） |
| 看后端日志 | `logs\LVHENG_APP.out.log`、`logs\LVHENG_APP.err.log` |
| 看网页日志 | `logs\LVHENG_WEB.out.log` |

## 四、坑与注意

1. **`mysql\my.ini` 必须是 GBK 编码**。用 UTF-8 存中文路径时 MySQL 按 ANSI 读，会报 `Can't find error-message file` 或 `Failed to set datadir` 起不来。
2. **所有 `.ps1` 必须 UTF-8 带 BOM + CRLF**，否则 PowerShell 5.1 按 ANSI 读中文路径变乱码（`D:\寰嬭　\jdk\bin\java.exe`），`Start-Process` 报 `DirectoryNotFoundException`。`.cmd` 用纯 ASCII + CRLF，第一行 `chcp 65001`。
3. 服务以 LocalSystem 运行，**AI Key 靠 install 脚本注入 `<env>`**；换 Key 要重新跑一次安装脚本（或直接改 `tools\service\LVHENG_APP.xml` 里的 env 再 `restart`）。
4. 装服务后不要再跑 `启动律衡.cmd`（会和服务的端口抢），要么用服务，要么卸载服务回手工模式。
5. `WinSW-x64.exe` 放在 `downloads\`，安装时复制成 `tools\service\LVHENG_APP.exe` 与 `LVHENG_WEB.exe`（WinSW 要求 xml 与 exe 同名同目录）。
