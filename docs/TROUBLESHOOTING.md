# 律衡故障对照

先跑体检，再按表处理。不要把 `secrets.env` 里的值贴到聊天或工单里。

```bash
sudo bash tools/deploy/doctor.sh
```

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\doctor.ps1
```

体检退出码：`0` 全部通过，`21` 只有警告（系统可以继续用），`20` 有故障。每一条 `CHECK fail` / `CHECK warn` 后面都有一行 `FIX`。

| 现象 | 常见原因 | 处理 |
|---|---|---|
| 浏览器打不开 `http://主机:8080` | 页面进程没起来，或 8080 被占用 | `doctor.sh`。Linux：`sudo bash tools/deploy/deploy.sh --yes --restart`。Windows：`deploy.ps1 -Yes -Restart`。页面和 `/health` 都在 8080。后端只应出现在 `127.0.0.1:18080`。 |
| 页面能开，接口一直转圈 / 502 | 本机 18080 上的后端没起来 | `curl -sS http://127.0.0.1:8080/health`。不是 200 就看 `/var/lib/lvheng/logs/backend.console.log` 和 `logs/sys-error.log`（Windows 在 `%ProgramData%\Lvheng\logs`）。 |
| 安装退出码 12 | 没给管理员新密码，或密码太弱，或库里仍是初始口令 | 重新执行并设置 `LVHENG_ADMIN_PASSWORD`。至少 10 位，含字母和数字，不要用 `admin123`。不要把密码写进文件。 |
| 体检报管理员仍是初始密码 | `sys_user` 里 admin 的哈希还是若依初始值 | 这是失败，不是警告。用上面的环境变量重跑 deploy。 |
| `/health` 为 503，`db` 为 `down` | MySQL 没启动，或 `lvheng` 用户口令与密钥文件不一致 | `sudo service mysql start`（或 Windows 服务里启动 MySQL）。然后重新执行 deploy。deploy 会按密钥文件里的口令执行 `ALTER USER`，不要手改 jar。 |
| `/health` 里 `redis` 为 `down` | Redis 没监听 127.0.0.1:6379 | `sudo service redis-server start`。Windows 便携版：`redis\redis-server.exe --port 6379 --bind 127.0.0.1`。 |
| 登录提示认证失败，重启之后尤其常见 | Redis 里的 token 被清掉，或 `LVHENG_TOKEN_SECRET` 换过 | 让用户重新登录。不要为了“修好登录”去改密钥；换密钥会使所有人掉线，这是预期行为。 |
| 日志里 `Access denied for user 'lvheng'` | 启动进程没有读到 `LVHENG_DB_PASSWORD` | 确认进程环境来自 `/etc/lvheng/secrets.env` 或 `%ProgramData%\Lvheng\secrets.env`。Windows 服务重新跑 `tools\service\install-services.ps1`（它会把密钥写进服务 XML）。然后 `deploy --restart`。 |
| 日志里 `Could not resolve placeholder 'LVHENG_...'` | 某个必填环境变量完全没有设置 | 删掉密钥文件里对应的空行，重新 deploy。脚本只在值为空时生成新值，不会覆盖已有值。 |
| 磁盘满、备份文件特别小 | 升级前的 `mysqldump` 失败 | 清出至少 2GB。升级脚本在备份小于约 200KB 时会中止且不会换版本（退出码 8）。 |
| `doctor` 警告 admin 仍是初始口令 | 库里的 admin 密码哈希还是若依初始值 | 请所里管理员登录后在界面修改。不要把新密码写进仓库。 |
| `doctor` 警告试用 / 未导入授权 | `lv_license` 没有正式授权行 | 把厂商给的 `.lic` 在「授权」页导入。试用 30 天、3 个席位，过期后只读，数据还在。签名密钥是 `LVHENG_LICENSE_SECRET`，须与 `tools/license/keygen.py` 一致。 |
| 授权提示签名不对 | 签发时用的密钥和服务器上的不一致 | 用服务器 `secrets.env` 里的 `LVHENG_LICENSE_SECRET` 重新签发，或把服务器密钥换成签发时那一把（改完要重启）。不要把密钥发到仓库。 |
| 授权提示不是这台机器 | 机器码变了（换网卡、克隆虚拟机） | 用界面上的机器码重新签发，或签发 `machine` 为 `*` 的站点授权。见 `docs/licensing.md`。 |
| 升级之后打不开，退出码 10 | 新版本健康检查失败，脚本已自动退回上一版 | 读升级日志里失败的那一段。修好后再升级。此时跑 `curl /health` 应该又是 200。 |
| 升级退出码 11 | 自动回滚也失败了 | 停止操作。用日志里的 `/var/lib/lvheng/backups/lvheng-时间.sql` 和 `releases/时间/ruoyi-admin.jar` 手工恢复，然后再启动。 |
| 想退回到更早的备份 | 脚本只保留最近一次升级的快照 | `rollback.sh` 只回到上一次升级。更早的 SQL 在 `backups/` 或 Windows 的 `tools/backup.ps1` 产物里，恢复会丢掉那次备份之后的数据，先跟所里确认。 |
| 重新执行 deploy 很慢或像在重装 | 正常情况下已导入的 SQL 会打印 `SKIP` | 若看到 `APPLY ruoyi/sql/ry_20261117.sql` 出现在已经有业务数据的库上，立刻中断。那份脚本会删表。正确行为是：已有 `sys_user` 且没有迁移记录时打印 `BASELINE` 而不是 `APPLY`。 |
| 新增了一张业务表的 SQL，升级没执行 | 文件没写进 `tools/deploy/sql-manifest.txt`，或被当成已 baseline | 新文件用 `migrate` 追加到 manifest 末尾，再跑 upgrade。不要改已经执行过的 bootstrap 文件。 |
| AI 功能提示未配置 | 没有 `HUOSHAN_API_KEY` | 向所里要密钥，写入 secrets 文件后 `deploy --restart`。`/health` 的 `ai` 变为 `configured` 即生效。不影响登录。 |
| Windows 服务安装失败，提示找不到 `D:\律衡` | 旧脚本把路径写死了 | 现已改为脚本所在目录，也可用环境变量 `LVHENG_ROOT`。密钥放到 `%ProgramData%\Lvheng\` 后再跑 `install-services.ps1`。 |
| 想验证“新安装已经建出 mysql\data 然后失败” | 普通的端口冲突发生在初始化之前，数据目录还没出现 | 只在测试机上设 `LVHENG_TEST_FAIL_AFTER_INIT=1` 再跑安装程序。它会在 `mysqld --initialize` 之后失败。正式安装不要设。说明见 `tools/installer/BUILD.md`。 |
| 安装或导入 SQL 时 MySQL 客户端一直不返回 | 端口能建立 TCP 连接，但对方不按 MySQL 协议回答 | 客户端带 `--connect-timeout=10`，大约 10 秒后失败退出。看 `%ProgramData%\Lvheng\logs\finalize-install.log`。 |
| 体检报 Druid 监控台开着且口令为空 | `statViewServlet` 被打开，但 `LVHENG_DRUID_PASSWORD` 是空的 | 这是失败。保持监控台关闭。口令为空时后端会强制关掉监控台；若探活仍看到 `/druid/login.html`，说明这层保护没生效，先不要对外发布。 |
| 端口 3306 / 6379 能从局域网访问到 | MySQL 或 Redis 绑在了 `0.0.0.0` | 改成只监听 `127.0.0.1` 后重启数据库和 Redis。对外只发布 8080，不要把 18080 暴露到公网。 |

健康检查的形状（没有密钥、没有客户数据）：

```json
{"code":200,"msg":"操作成功","data":{"db":"up","redis":"up","ai":"not-configured","status":"up","version":"3.9.2","ok":true}}
```

数据库或 Redis 不通时，HTTP 状态是 503，`data.ok` 为 `false`，`db` / `redis` 为 `down`。
