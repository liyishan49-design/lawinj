# 律衡部署与运维（给人看的短说明）

完整步骤、退出码和判断分支在 `docs/AI-DEPLOY.md`。故障对照在 `docs/TROUBLESHOOTING.md`。

装好之后，所里不需要再找原开发者。在能登录这台机器的前提下，按下面四条命令做安装、体检、升级和回滚。

## 只要准备这些

- 一台内存不少于 2GB、磁盘剩余不少于 2GB 的 Windows 或 Linux 机器。
- Java 17 或更新版本。MySQL 8 和 Redis 如果还没有，Linux 脚本会尝试安装；Windows 用安装包自带的 `mysql\`、`redis\`，或本机已经在跑的服务。
- 不要把数据库口令、Token 密钥、授权签名密钥写进代码库。第一次安装时脚本会在机器上生成，放在系统目录里：
  - Linux：`/etc/lvheng/secrets.env`
  - Windows：`C:\ProgramData\Lvheng\secrets.env`

需要你本人决定的只有三件事（可以事后再做）：管理员新密码、授权文件（`.lic`，没有就先用 30 天试用）、是否要公网域名。合同 AI 要用的模型密钥也由你提供，不提供则 AI 功能保持关闭，不影响登录和办案。

## 四条命令

Linux（在项目根目录）：

```bash
sudo bash tools/deploy/deploy.sh --yes
sudo bash tools/deploy/doctor.sh
sudo bash tools/deploy/upgrade.sh --yes
sudo bash tools/deploy/rollback.sh --yes
```

Windows（PowerShell）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\deploy.ps1 -Yes
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\doctor.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\upgrade.ps1 -Yes
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\rollback.ps1 -Yes
```

装好后浏览器只开 `http://本机:8080`。健康检查也是这个端口的 `/health`。第一次安装必须给管理员设一个新密码（至少 10 位，同时有字母和数字，不能是 `admin123`），用环境变量 `LVHENG_ADMIN_PASSWORD` 传给脚本。密码不会写进日志或文件。已经改过的库再跑安装不会再要一次，除非加上重置参数。体检时如果管理员还是初始密码，或者 Druid 监控台开着却没有口令，结果是失败而不是提醒。

每条命令的最后一行都是 `LVHENG_STATUS=` 开头的一行 JSON。`"ok":true` 表示成功。升级前会先备份数据库和程序文件；健康检查失败会自动退回上一版。还没做过升级时，回滚会提示没有快照，这是正常的。

原来的「启动律衡」、Windows 服务安装和每日备份脚本仍然可以用，新脚本会读同一套密钥，不会再要求把口令写死在 `D:\律衡`。Windows 安装脚本是 `tools/installer/lvheng.iss`，它带上的服务配置是 `tools/service/LVHENG_APP.xml`（后端 `127.0.0.1:18080`）和 `LVHENG_WEB.xml`（页面 8080）。在 Windows 上用 ISCC 编译，说明见 `tools/installer/BUILD.md`。启动时如果旧配置仍写着 8080 或没绑回环地址，脚本会改掉并在控制台记下改了什么；改不了就中英文报错并拒绝启动。没跑过部署脚本的安装包，管理员若仍是初始密码，登录后只能先改密码，其它接口会返回 403。
