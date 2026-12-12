# LawinJ 客户端（Windows 桌面壳）

把 LawinJ（浏览器版）包成一个像应用一样的桌面窗口：双击即开、独立图标、托盘常驻、可开机自启。窗口标题和关于框显示 LawinJ。可执行文件名仍是 `律衡客户端.exe`，安装脚本按这个文件名查找。

## 一、它是什么

- 外壳：C# WinForms 小 exe（约 56 KB），内嵌 **WebView2** 内核显示律衡页面。
- 内核：用系统自带的 Microsoft Edge WebView2 运行时（本机已有 158.0.4370.33），**不打包 Chromium**，所以整个客户端只有约 1 MB。
- 服务端：仍是 `D:\律衡` 里的后端（8080）+ 前端（8081），客户端只是把 8081 装进一个窗口。

## 二、安装位置（重要：必须是纯英文路径）

> **WebView2 内核要求宿主程序所在目录是纯英文路径。**
> 放在含中文的目录（例如 `D:\律衡\client\运行\`）会直接报
> `浏览器内核启动失败：灾难性故障 (异常来自 HRESULT:0x8000FFFF)`。

已实测四种组合：

| 目录 | exe 文件名 | 结果 |
| --- | --- | --- |
| 含中文 | 英文 | 失败（E_UNEXPECTED） |
| 英文 | 含中文 | **正常** |
| 含中文 | 含中文 | 失败 |
| 英文 | 英文 | 正常 |

所以：**目录用英文，exe 名字可以叫「律衡客户端.exe」**。

当前正式安装位置：`D:\LawDeskClient\`

```
D:\LawDeskClient\
  律衡客户端.exe                       ← 主程序（双击运行）
  Microsoft.Web.WebView2.Core.dll      ← WebView2 SDK
  Microsoft.Web.WebView2.WinForms.dll
  WebView2Loader.dll
  offline.html                         ← 连不上服务器时的说明页
  assets\app.ico                       ← 图标
  logs\client.log                      ← 运行日志（排错用）
```

桌面快捷方式：`律衡客户端.lnk` → `D:\LawDeskClient\律衡客户端.exe`

## 三、怎么用

- 双击桌面「律衡客户端」或 `D:\LawDeskClient\律衡客户端.exe`。
- 窗口里就是律衡，登录方式和浏览器里一样（账号密码由服务端管）。
- 托盘图标（右下角）右键菜单：
  - 打开律衡
  - 重新连接服务器
  - 服务器：`http://localhost:8081`（只读显示）
  - 开机自动启动（勾选后在注册表 `HKCU\...\Run` 写 `LawDeskClient`）
  - 关闭窗口时：最小化到托盘（默认）/ 退出程序
  - 打开配置文件 / 关于 / 退出
- 配置文件：`%APPDATA%\LawDesk\client.ini`（可改 `serverUrl`、`closeAction`、`autostart`）
- 连不上服务器时窗口会显示 `offline.html` 说明页，可点「重试」或「打开配置」换服务器地址。

## 四、重新编译

```powershell
# 在 D:\律衡\client 下
powershell -NoProfile -ExecutionPolicy Bypass -File build-client.ps1
```

脚本做三件事：用 `csc.exe`（.NET Framework 4.8 自带，无需装 SDK）编译 `Client.cs` → 输出到 `运行\律衡客户端.exe` → 复制到 `D:\LawDeskClient\`。

编译依赖 `运行\` 目录里已有的三个 WebView2 DLL（来自 nuget 包 `Microsoft.Web.WebView2 1.0.4370.26`）。

## 五、排错

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `灾难性故障 (0x8000FFFF)` | 安装目录含中文 | 把整个文件夹移到英文路径，如 `D:\LawDeskClient` |
| `请求的资源在使用中 (0x800700AA)` | 同一个 WebView2 用户数据目录被别的实例占用 | 关掉其它客户端窗口/进程后再开 |
| 白色空白页 | 8081 没起来 | 先跑 `D:\律衡\tools\start-all.ps1` 或确认 `LVHENG_WEB` 服务在跑 |
| 打不开/闪退 | 日志看 `logs\client.log` | 日志里有 `MainForm init` / `core ready` / `nav done` 三个阶段记录 |

诊断用环境变量（一般不用）：
- `LV_WEBDATA`：指定 WebView2 用户数据目录（隔离多实例用）
- `LV_WEBARGS`：追加浏览器参数，如 `--remote-debugging-port=9333`，之后可访问 `http://127.0.0.1:9333/json/list` 看页面标题与 URL
