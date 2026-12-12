# LawinJ

LawinJ = Law in Jiang.

LawinJ 是给律师事务所自托管的合同与法务工作台，基于 [RuoYi-Vue](https://gitee.com/y_project/RuoYi-Vue) 3.9.2 开发。合同、客户和案件数据放在所内自己的服务器上，不依赖外部 SaaS。

## 它做什么

- **合同审查**：按规则扫合同，标出风险、缺失条款和修改建议，可导出带修订痕迹的 Word。
- **法条检索与核对**：在本地法条库里查现行法律，并核对条文原文与效力。
- **法律文书模板**：按模板撰写、填充和导出文书。
- **案件管理**：案件台账、期限、证据清单、客户档案和审批。
- **所内自托管**：面向律所部署。页面、数据库和文件都在自己的机器上。

## 界面

截图待补充。公开仓库准备好后，把图片放在 `docs/screenshots/`，并在这里补上：

- 登录页
- 工作台首页
- 合同审查
- 法条核对
- 案件台账

## 快速开始

需要 JDK 17、Maven、Node.js 18 或更新版本、MySQL 8、Redis。Windows 安装包和 Linux 部署脚本会准备运行环境并生成密钥，密钥写在系统目录，不进本仓库。

Linux：

```bash
sudo bash tools/deploy/deploy.sh --yes
sudo bash tools/deploy/doctor.sh
```

Windows（PowerShell）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\deploy.ps1 -Yes
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\doctor.ps1
```

第一次安装要设置环境变量 `LVHENG_ADMIN_PASSWORD`（至少 10 位，同时含字母和数字）。脚本不会把这枚密码写入仓库或日志。完整步骤、退出码和回滚见 `docs/AI-DEPLOY.md` 与 `docs/AI-DEPLOY-zh.md`。装好后只开 `http://本机:8080`，健康检查是同一端口的 `/health`。

从源码编译：

```bash
cd ruoyi && mvn -DskipTests package
cd ../ruoyi-ui && npm install && npm run build:prod
```

开发时的页面服务是 `npm run dev`（在 `ruoyi-ui` 目录）。Windows 上也可以用仓库根目录的启动脚本拉起本机依赖。数据库变更顺序见 `docs/migrations/MIGRATIONS.md`。

## 配置

复制 `tools/deploy/secrets.env.example` 为系统上的密钥文件（Linux：`/etc/lvheng/secrets.env`，Windows：`%ProgramData%\Lvheng\secrets.env`，或安装目录下的 `config/secrets.env`）。把每个 `CHANGE_ME` 换成自己生成的值，例如 `openssl rand -hex 32`。示例文件可以提交，填好的密钥文件不行。

| 变量 | 作用 |
|---|---|
| `LVHENG_DB_PASSWORD` | 业务库账号 `lvheng` 的密码 |
| `LVHENG_TOKEN_SECRET` | 登录 JWT 签名密钥，至少 32 位。未设置或过短时后端拒绝启动 |
| `LVHENG_LICENSE_SECRET` | 授权文件 HMAC 密钥，须与 `tools/license/keygen.py` 使用同一值 |
| `LVHENG_DRUID_PASSWORD` | Druid 监控台口令。留空则监控台保持关闭 |
| `HUOSHAN_API_KEY` | 合同 AI 的模型密钥。留空则 AI 功能关闭，不影响登录和办案 |
| `LVHENG_ADMIN_PASSWORD` | 仅安装时使用，用来替换管理员初始口令 |
| `LVHENG_FILE_ROOT` | 案卷原件目录 |
| `LVHENG_OCR_BASE_URL` | 本机 OCR 侧车地址 |
| `LVHENG_SIGN_PFX_PASSWORD` | 仅在签名用的电脑上设置，给代码签名证书用。不要写入仓库 |

`config/secrets.ini.example` 是同一套变量的另一份示例。

## 安全

直接导入 `ruoyi/sql/ry_20261117.sql`、又没有跑部署脚本时，管理员账号是 `admin`，口令是若依上游种子库里的公开初始口令 `admin123`。登录页不会预填这枚口令。第一次登录后，系统只放行修改密码，其它接口返回 403，直到口令不再是这枚初始哈希。部署脚本会要求 `LVHENG_ADMIN_PASSWORD`，并拒绝 `admin123`。

新建用户用的初始口令（参数 `sys.user.initPassword`）在种子库里是空的。创建或导入用户之前，先在「参数设置」里填一枚足够长的口令。

请换成自己的数据库口令、JWT 密钥和授权密钥。不要把 `secrets.env`、`secrets.ini`、`db.ini`、`.pfx` 或私钥提交进仓库。若这套代码曾经在私人仓库里跑过，请轮换当时用过的数据库口令、`LVHENG_TOKEN_SECRET`、`LVHENG_LICENSE_SECRET`、模型 API 密钥，以及代码签名证书口令。公开树里已经没有这些值，但旧的私人历史里有过。

## 许可证

LawinJ 自有代码以 **GNU AGPL-3.0** 许可，全文见 `LICENSE`。在服务器上跑修改过的版本、并让别人通过网络使用时，需要按 AGPL 第 13 条向这些用户提供对应源码。

RuoYi-Vue 部分仍是 MIT，声明保留在 `ruoyi/LICENSE`。第三方组件和与 AGPL 一起分发时要注意的许可证见 `NOTICE` 与 `THIRD_PARTY_LICENSES.md`。

## 贡献

本项目暂不接受外部代码贡献（欢迎提 Issue）。

## 部署与支持

提供付费部署和运维支持，联系 liyishan49@gmail.com。

英文版产品站点：https://lawdesk.pages.dev

---

## English

LawinJ = Law in Jiang.

LawinJ is a self-hosted workbench for law firms: contract review, statute lookup and verification, legal document templates, and case management. It is built on RuoYi-Vue. Data stays on the firm's own server.

Screenshots are not in the tree yet. The Chinese section above is the full guide. Short version: install with `tools/deploy/deploy.sh` (Linux) or `tools/deploy/windows/deploy.ps1` (Windows), put secrets in the environment file from `tools/deploy/secrets.env.example`, and change the administrator password before anyone else can use the system. A source install that loads the upstream seed database starts with user `admin` and the public RuoYi bootstrap password `admin123`; the application blocks every other feature until that password is changed. Set `LVHENG_TOKEN_SECRET` to at least 32 characters or the backend will refuse to start.

License: GNU AGPL-3.0 (`LICENSE`). The RuoYi-Vue portions remain MIT (`ruoyi/LICENSE`). See `THIRD_PARTY_LICENSES.md` before you ship MySQL, Redis, or the Windows client.

This project is not accepting external code contributions yet. Issues are welcome. Paid deployment and support: liyishan49@gmail.com. The separate English edition site is https://lawdesk.pages.dev.
