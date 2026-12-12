# 安全

LawinJ 的安全问题请发到 liyishan49@gmail.com。不要开公开 Issue，也不要在邮件里附上仍然有效的密钥或客户材料。说明版本、部署方式（源码、安装包或部署脚本）和复现步骤即可。

使用前请做这几件事：

- 把管理员初始口令改掉。源码导入种子库后，账号是 `admin`，口令是若依上游的公开初始口令 `admin123`。第一次登录后，系统会拦住其它功能，直到这枚口令被换掉。部署脚本要求用环境变量 `LVHENG_ADMIN_PASSWORD` 在安装时换掉，并拒绝 `admin123`。
- 自己生成 `LVHENG_TOKEN_SECRET`（至少 32 位）、`LVHENG_DB_PASSWORD` 和 `LVHENG_LICENSE_SECRET`。示例在 `tools/deploy/secrets.env.example`。空的或过短的 JWT 密钥会让后端拒绝启动。
- 新建用户前，在参数设置里填写 `sys.user.initPassword`。种子库里这一项是空的。
- 不要把 `secrets.env`、`secrets.ini`、`db.ini`、`.pfx`、私钥或模型 API 密钥提交进 git。
- Druid 监控台默认关闭。只有在设置了 `LVHENG_DRUID_PASSWORD` 之后才可能打开。

如果你或所里的机器曾经用过本仓库私人历史里的配置，请轮换这些密钥：数据库口令、`LVHENG_TOKEN_SECRET`、`LVHENG_LICENSE_SECRET`、模型 API 密钥（`HUOSHAN_API_KEY`）、代码签名证书口令（`LVHENG_SIGN_PFX_PASSWORD`）。公开树里已经换成环境变量或占位符；旧的私人提交里出现过真实值。

## English

Report security issues privately to liyishan49@gmail.com. Do not open a public issue, and do not include live secrets or client files.

Change the bootstrap administrator password before real use. A source install of the seed database signs in as `admin` with the public RuoYi password `admin123`, and the application blocks everything else until it is changed. Generate your own `LVHENG_TOKEN_SECRET` (at least 32 characters), database password, and license HMAC key. If a machine ever ran with secrets taken from the private git history, rotate the database password, JWT secret, license key, model API key, and code-signing certificate password.
