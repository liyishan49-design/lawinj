# 编译律衡安装包

安装脚本是 `tools/installer/lvheng.iss`（Inno Setup 6；上一版曾用 6.7.4 编过）。编出来的是一份独立安装程序：JDK、Python、MySQL、Redis、WinSW、后端 jar、前端 dist、部署脚本都在里面。第三方大文件不进 git。这一版在 Linux 上对过 staging 和脚本语法，ISCC 仍要在 Windows 上编译。

工作区里的 `tools/service/LVHENG_APP.xml` 不会打进安装包。开发机上那份文件可能是 skip-worktree，里面有真密钥，在那台机器上编译会把密钥封进 `Setup.exe`。安装包只带 `LVHENG_APP.xml.example` 和 `LVHENG_WEB.xml.example`（装到目标机器上时文件名是 `LVHENG_APP.xml` / `LVHENG_WEB.xml`）。安装过程把模板里的 `__LVHENG_ROOT__` 换成这次的安装目录，并在 `%ProgramData%\Lvheng\secrets.env` 和 `db.ini` 生成本机密钥，跟 `tools/deploy/windows/deploy.ps1` 用的是同一个目录。密钥不进仓库，也不写进安装目录里的 XML。

页面和 `/health` 仍是 8080，后端仍只听 `127.0.0.1:18080`。

本机是 Linux 时可以准备 staging、做语法检查，但 ISCC 本身是 Windows 程序。在 Windows 上按下面的顺序做。

## 1. 先编出程序

ISCC 找不到这两个产物会直接失败，并说明缺的是哪一个：

- 在 `ruoyi` 下执行 `mvn -DskipTests package`，得到 `ruoyi/ruoyi-admin/target/ruoyi-admin.jar`
- 在 `ruoyi-ui` 下执行 `npm run build:prod`，得到 `ruoyi-ui/dist/index.html`

## 2. 准备运行时（不要提交）

安装 [Inno Setup 6](https://jrsoftware.org/isdl.php) 之后，在仓库根目录运行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\installer\prepare-payload.ps1
```

脚本把固定版本下载到 `tools/installer/staging`（已在 `.gitignore`），并用校验和核对。对不上就删除下载并停止。需要能访问 GitHub、python.org 和 `cdn.mysql.com`。

| 组件 | 版本 | 校验 |
|---|---|---|
| Eclipse Temurin JDK | 17.0.12+7（Windows x64 zip） | Adoptium 发布的 SHA256 |
| Python 嵌入式包 | 3.12.7 amd64 | python.org SPDX 里的 SHA256 |
| MySQL Community | 8.0.40 winx64 zip | 官方 `.zip.md5`，同时核对 SHA256 |
| Redis for Windows | 5.0.14.1（tporadowski，对应仓库文档里的 5.0.14） | 钉死 GitHub Release 那个 zip 的 SHA256（上游没有单独的校验文件） |
| WinSW | 2.12.0 的 `WinSW-x64.exe` | 钉死 GitHub Release 那个 exe 的 SHA256 |

staging 里会有 `jdk\`、`runtime\python\`、`mysql\`、`redis\`、`downloads\WinSW-x64.exe`。调试符号和 MySQL 的 include / 测试套件不会放进去。`staging\_cache` 只是下载缓存，安装脚本不会打包它。

## 3. 编译

```bat
"C:\Program Files (x86)\Inno Setup 6\ISCC.exe" tools\installer\lvheng.iss
```

也可以在 Inno Setup 里打开 `lvheng.iss` 再点 Compile。产物是 `tools/installer/output/Lvheng-Setup.exe`（这个目录不要提交）。

staging 缺 `java.exe`、`python.exe`、`mysqld.exe`、`redis-server.exe` 或 `WinSW-x64.exe` 时，ISCC 会马上失败，并提示先跑 `prepare-payload.ps1`。`[Files]` 里的脚本和 cmd 都按仓库里的文件名逐个写死。`*.ps1` / `*.cmd` 会把开发机上没进 git 的本地文件（例如自己写的停止脚本）一并打进去，所以不再用这种通配。`ruoyi-ui\dist\*` 和 staging 里的运行时目录仍是整目录，因为那是构建产物和解压出来的运行时，不是脚本。

## 安装到哪

默认目录是系统盘的 `\律衡`，也就是 Inno 的 `{sd}\律衡`。系统盘是 C: 时就是 `C:\律衡`，不是写死的 `D:\律衡`。向导里可以改成别的目录。复制完成后 `tools\installer\finalize-install.ps1` 把服务 XML、`mysql\my.ini`、`redis\redis-service.conf` 里的路径改成这次的 `{app}`。`my.ini` 按 GBK 保存（路径只有 ASCII 时就是 ASCII），因为 MySQL 在 Windows 上用系统 ANSI 代码页读配置，UTF-8 的中文路径会报找不到 datadir。

数据目录还是空的时候，收尾脚本会做一次 `mysqld --initialize-insecure`，把 root 和业务账号 `lvheng` 的口令设成刚生成的那一套，再按 `tools/deploy/sql-manifest.txt` 把表和初始数据导入（`deploy.ps1` 用的就是 `Apply-LvSql`，已经记过的文件会跳过），然后关掉进程。页面仍是 8080，后端仍是 `127.0.0.1:18080`。

MySQL 默认听 3306，Redis 默认听 6379。数据目录还是空的时候，被占用会在 3307–3399 或 6380–6479 里挑一个空闲端口，成功之后才写进 `mysql\my.ini`、`redis\redis-service.conf`、`%ProgramData%\Lvheng\db.ini`（`mysql_port` / `redis_port`）和 `secrets.env`（`LVHENG_MYSQL_PORT` / `LVHENG_REDIS_PORT`）。后端启动参数会带上同一个 JDBC URL 和 `spring.data.redis.port`。已经有数据目录时，`my.ini` 和 `redis-service.conf` 里的端口优先；`LVHENG_MYSQL_PORT` / `LVHENG_REDIS_PORT`（或 `-MysqlPort` / `-RedisPort`）只有和原来不同、并且那个端口当时没人听，才会改。指定的端口被占用就马上失败，不改 `my.ini`，也不改 `secrets.env` / `db.ini`，更不会拿这套口令去连别的目录里的 MySQL。改端口之后如果后面的步骤失败，配置会改回失败前的内容。页面仍是 8080，后端仍是 `127.0.0.1:18080`。

收尾脚本挂在 `[Files]` 最后一个条目 `install-marker.txt` 的 `AfterInstall` 上。Inno Setup 6.7.4 里，在 `AfterInstall` 中 `RaiseException` 只会变成 “Internal error: Expression error”，然后继续创建快捷方式和卸载登记，安装仍算成功。所以这里只记下退出码。等 `ssPostInstall`（卸载登记已经写好）再运行 `{uninstallexe} /VERYSILENT /SUPPRESSMSGBOXES /NORESTART`，删掉这次复制的程序文件、开始菜单和“已安装”项。`GetCustomSetupExitCode` 在失败时返回 4，静默安装因此不是 0。图形安装用普通提示框说明退出码和日志路径，不再弹出 Internal error。

如果这个目录里原来就有一份已完成的 `mysql\data\mysql`（没有 `.lvheng-incomplete`），收尾失败后什么都不停、也不跑卸载程序。正式库的进程会被收尾脚本重启，进程号已经变了，不能按安装前的快照去结束它们。密钥和数据库留在原地。

只有新目录（当时还没有这份数据库）失败时，才先停掉可执行文件在 `{app}` 下的进程，并删除二进制也在这个目录下的 `LVHENG_*` 服务，等它们退出后再跑 `{uninstallexe}`。其他目录里的 MySQL（例如正在听 3306 的正式库）和它的服务不会动。`%ProgramData%\Lvheng` 里的密钥不是安装程序复制的，也不会被删。

这次失败不会给 `[UninstallDelete]` 增加 `{app}\logs`。正常卸载仍然留下日志，见下面「卸载会留下什么」。新安装失败时，收尾脚本自己创建的 `logs`、`mysql\my.ini` 和 `redis\redis-service.conf` 不在安装程序的文件清单里，卸载程序删不掉，目录就会剩下。所以只在这条失败路径上，卸载之后再删这些残留；如果目录里只剩它们（没有已完成的 `mysql\data`，也没有原来就在那儿的其他文件），把整个安装目录删掉。

如果是一次新安装，收尾失败前已经 `mysqld --initialize` 出了数据目录，会在数据目录里写下 `.lvheng-incomplete`。失败时把整个 `mysql\data` 挪到 `%ProgramData%\Lvheng\data-incomplete\<时间>`，不删除。下一次装到同一目录不会把它当成“已有正式库”而跳过清理，也可以重新初始化。收尾全部成功才会删掉这个标记。

要在测试机上专门走到这条“数据目录已经建出来、然后失败”的路径，在启动安装程序之前设 `LVHENG_TEST_FAIL_AFTER_INIT=1`。`finalize-install.ps1` 读到它就在 `mysqld --initialize` 成功之后立刻以非 0 退出。这只给测试用，正式安装不要设。已经有数据目录时这个变量不会重新初始化，也不会在这里失败。

```bat
set LVHENG_TEST_FAIL_AFTER_INIT=1
Lvheng-Setup.exe /SILENT /DIR=C:\律衡失败测试
```

预期是安装程序退出码 4，`C:\律衡失败测试` 不留在磁盘上，`%ProgramData%\Lvheng\data-incomplete\<时间>` 里有那份没删掉的数据目录，日志在 `%ProgramData%\Lvheng\logs\finalize-install.log`。测完把这个环境变量删掉。

收尾日志另外写一份到 `%ProgramData%\Lvheng\logs\finalize-install.log`，卸载之后还能看。`mysql` 和 `mysqladmin` 带 `--connect-timeout=10`，并且只要同时用了 `--defaults-extra-file`，那个参数必须排在第一个。`mysqldump` 在 MySQL 8.0 里没有 `connect-timeout`，所以不带。对方端口能连上但不说话时，`mysql` / `mysqladmin` 大约 10 秒后失败，不再一直等。

## 装好之后

开始菜单「安装 Windows 服务」运行 `install-services.ps1`。如果 `LVHENG_MYSQL`、`LVHENG_REDIS`、`LVHENG_APP`、`LVHENG_WEB` 里有任何一个不是停止状态，脚本会先说明继续会拆掉正在跑的律衡，要求输入 `确认`（或 `YES`），或者带 `-Force`。直接回车、非交互、或 `-Quiet` 都不会拆。没有在跑的服务时，仍会按原来的方式重装同名服务。没有注册成 Windows 服务、只是手工占着 MySQL、Redis、18080 或 8080 这些端口的进程，安装服务时仍会停掉，否则端口让不出来。MySQL 和 Redis 用的是 `my.ini` / `redis-service.conf` 里选定的端口。

收尾脚本已经按清单导入过 SQL。要装成 Windows 服务（或再跑一遍部署），在安装目录执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\deploy.ps1 -Yes -Service
```

`-Yes` 表示同意改这台机器。部署脚本会把 `-Force` 传给服务安装，因为这次本来就要重装服务。它也会优先使用安装目录里的 `jdk\bin\java.exe`（系统 PATH 上没有 java 时）。密钥已经在 `%ProgramData%\Lvheng\`，部署脚本沿用，不会另造一套把 root 口令冲掉。

对外只开 8080。不要把 `127.0.0.1:18080` 暴露到局域网以外。

## 卸载会留下什么

卸载 Windows 服务，或在「应用和功能」里卸载律衡，都**故意留下**这些，避免把案件库和本机密钥一起删掉：

- 安装目录里的 `mysql\data`（Inno 只删它复制进去的文件，初始化出来的数据目录不在这份清单里）
- 安装目录里的 `logs`
- `%ProgramData%\Lvheng`（`secrets.env`、`db.ini`、`mysql-root.cnf`、`mysql-app.cnf`）

要连数据一起删干净：

1. 管理员运行 `tools\service\卸载服务-右键以管理员运行.cmd`，确认四个 `LVHENG_*` 服务已经没有。
2. 在「应用和功能」里卸载律衡。如果向导删不掉残留文件，再删掉整个安装目录（默认是系统盘的 `\律衡`）。
3. 删掉 `%ProgramData%\Lvheng`。

## 脚本编码

带中文的 `.ps1` 必须是 UTF-8 带 BOM，否则 Windows PowerShell 5.1 会按系统 ANSI（中文 Windows 上是 GBK）去读，点源 `repair-backend-bind.ps1` 会直接解析失败。检查：

```powershell
python tools\check-ps1-bom.py
```
