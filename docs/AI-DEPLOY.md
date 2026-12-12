# 律衡 LawDesk — AI deployment runbook

Follow this file from top to bottom on the customer's machine. Do not invent passwords, do not commit secrets, and do not edit application business code to make a deploy succeed. The scripts are idempotent: if a step already succeeded, run the same command again.

Human summary (Chinese): `docs/AI-DEPLOY-zh.md`. Symptom map: `docs/TROUBLESHOOTING.md`.

## What "done" looks like

- `GET http://127.0.0.1:8080/health` returns HTTP 200 and JSON whose `data.ok` is `true`, `data.db` is `up`, `data.redis` is `up`.
- `GET http://127.0.0.1:8080/` returns HTTP 200 and the Vue shell. The UI and the health check are the same port.
- The last stdout line of every script is `LVHENG_STATUS=` plus a single JSON object. `"ok":true` and `"exit":0` means success.
- Secrets exist only in `/etc/lvheng/secrets.env` (Linux) or `%ProgramData%\Lvheng\secrets.env` (Windows), mode `600` / ACL locked down. They are not in the git tree.

## Ask the human only for these

Ask, then wait. Do not guess.

| Need | When | If they decline |
|---|---|---|
| New admin password | Before the first deploy can succeed, and again only if you pass `--reset-admin-password`. At least 10 characters, with a letter and a digit. Not `admin123` or another obvious default. Pass `LVHENG_ADMIN_PASSWORD` (preferred) or `--admin-password`. A terminal with no value prompts twice and does not echo. | Deploy exits 12. It will not report success while `admin` still has the stock password. Do not write the password into a file or the log. |
| License file (`.lic`) | They have a signed license. Import it in the product's license page after login. The signing key is `LVHENG_LICENSE_SECRET` in the secrets file; `tools/license/keygen.py` must use the same value. | The system runs a 30-day, 3-seat trial. That is not an outage. |
| Public hostname or TLS certificate | They want a name other than `http://<lan-ip>:8080`. | Keep port 8080. Do not install a new web server unless they ask. |
| `HUOSHAN_API_KEY` | They want contract AI. Put it in the secrets file (one line) and restart. | Leave it unset. `/health` reports `ai=not-configured` and `ok` can still be true. |

Do not ask them for the database password, token secret, Druid password, or license signing key. The deploy script generates those.

## Where things live

| Item | Linux | Windows |
|---|---|---|
| One-step deploy | `sudo bash tools/deploy/deploy.sh --yes` | `powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\deploy.ps1 -Yes` |
| Self-check | `sudo bash tools/deploy/doctor.sh` | `powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\doctor.ps1` |
| Upgrade | `sudo bash tools/deploy/upgrade.sh --yes` | `powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\upgrade.ps1 -Yes` |
| Rollback (one previous upgrade) | `sudo bash tools/deploy/rollback.sh --yes` | `powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\rollback.ps1 -Yes` |
| Secrets | `/etc/lvheng/secrets.env` and `db.ini` | `%ProgramData%\Lvheng\secrets.env` and `db.ini` |
| Runtime jar, dist, logs, backups | `/var/lib/lvheng/` | `%ProgramData%\Lvheng\` |
| SQL order | `tools/deploy/sql-manifest.txt` | same file |

The older portable Windows helpers are still in place and are what a packaged `D:\律衡` tree uses: `tools/start-all.ps1`, `tools/start-backend.ps1`, `tools/service/install-services.ps1`, `tools/backup.ps1`, `tools/restore.ps1`. `start-backend.ps1` and `install-services.ps1` now read the ProgramData secrets file and no longer assume the tree only exists at `D:\律衡`. Prefer the `tools/deploy` commands above when an agent is driving the machine.

Override the published port with `--http-port` / `-HttpPort` or `LVHENG_HTTP_PORT`. There is no separate web port.

## Port

The installed system publishes **only port 8080**. That port serves the Vue UI, `/prod-api` (and `/dev-api`), and `/health`.

The Spring process listens on `127.0.0.1:18080` and is not a second service you open in a browser or a firewall. `tools/serve-dist.py` on 8080 is the existing proxy: browser routes such as `/lv/case/list` stay on the UI, and `/prod-api/lv/case/list` is forwarded to the backend. Putting both on the Spring port would make those two URLs the same path. `npm run dev` is only for people changing the UI; it still uses port 8081 and proxies to `127.0.0.1:18080`.

The Windows installer script is `tools/installer/lvheng.iss`. It packages the built jar, `ruoyi-ui/dist`, `tools/serve-dist.py`, and the service files it would start from: `tools/service/LVHENG_APP.xml` (`--server.port=18080 --server.address=127.0.0.1`) and `tools/service/LVHENG_WEB.xml` (page port 8080). Compile it with ISCC on Windows; see `tools/installer/BUILD.md`. The script contains no secrets.

`start-services.ps1`, `install-services.ps1`, `start-all.ps1`, and `start-backend.ps1` run `tools/service/repair-backend-bind.ps1` before the backend starts. If that XML or the listen settings still say port 8080, or the bind is not loopback, the script rewrites them to `127.0.0.1:18080` and logs the change in Chinese and English. If the file cannot be rewritten, startup stops with the same two languages.

A packaged install does not run `deploy.ps1`, so the stock `admin123` hash can still be in the database. Login is allowed, `getInfo` returns `mustChangePassword: true`, the UI stays on the password page, and other APIs return code 403 until the password changes. The password hash is not kept in the Redis session; the flag is recorded at login and cleared when the password is updated.

## Exit codes

| Code | Meaning | What to do |
|---|---|---|
| 0 | Success | Continue to the next step. |
| 1 | Bad arguments, or a human terminal refused to run without `--yes` / `-Yes` | Re-run with the flag. Non-interactive stdin is accepted without a prompt. |
| 2 | Environment check failed (Java &lt; 17, disk, memory, port taken by another program) | Read the `FIX` line. Do not open extra ports in the security config. |
| 3 | MySQL or Redis missing or not started | Install or start them. Linux deploy installs them with apt/dnf when it is root and they are absent. |
| 4 | Database create or SQL file failed | The failed file was not recorded. Fix the SQL error printed above the status line and re-run. Re-running does not repeat files already recorded. |
| 5 | Build failed | Java/Maven or Node failed. A pre-built `ruoyi-admin.jar` and `ruoyi-ui/dist/index.html` let you pass `--skip-build`. |
| 6 | Process did not stay up | Read `/var/lib/lvheng/logs/backend.console.log`. |
| 7 | `/health` failed | Run `doctor.sh`. If this was an upgrade, the script already tried to roll back (see 10/11). |
| 12 | Admin password missing, too weak, or still the stock hash | Pass a new `LVHENG_ADMIN_PASSWORD` and re-run. The value is not logged. |
| 8 | Backup failed, upgrade did not switch versions | Fix disk or MySQL root login. The running app was left as it was. |
| 10 | Upgrade failed and rollback succeeded | The previous jar and database backup are back. Read the error, then try the upgrade again only after the cause is fixed. |
| 11 | Upgrade failed and rollback failed | Stop. Restore manually from the path in the log (`/var/lib/lvheng/backups/lvheng-*.sql` and `releases/<stamp>/`). |
| 20 | Doctor found a failure | Follow each `FIX` line, then re-run doctor. |
| 21 | Doctor found only warnings | The system can be up. Read the warnings (missing AI key, trial license, demo accounts). A stock admin password is a failure (exit 20), not a warning. |

## Linux procedure

Work from the repository root (or the unpacked package that still contains `tools/deploy`).

### 1. Preconditions

```bash
java -version          # 17 or newer
python3 --version      # used for JSON and the frontend server
id                     # root, or passwordless sudo
df -Pm /var            # at least 2048 MB free
```

Expected: Java reports 17+ and `df` shows more than 2048 in the available column. Node and Maven are required only when `ruoyi-admin.jar` or `ruoyi-ui/dist/index.html` is missing.

Decision: if Java is missing, install OpenJDK 17+ and start again at this step. Do not continue.

### 2. Deploy

```bash
sudo LVHENG_ADMIN_PASSWORD='choose-a-real-one' bash tools/deploy/deploy.sh --yes
```

The password must be at least 10 characters and contain a letter and a digit. `admin123` is rejected. On a second run, if `admin` was already changed, omit the variable. Pass `--reset-admin-password` only when you mean to replace it. The script hashes with the same `BCryptPasswordEncoder` RuoYi uses and stores only the hash.

What it does, in order: check OS resources, install and start MySQL and Redis if needed, generate any missing secrets under `/etc/lvheng` (it will not replace secrets that already exist), create database `lvheng` and user `lvheng`, apply `tools/deploy/sql-manifest.txt` once, build only if the jar or `dist` is missing, copy them to `/var/lib/lvheng/app`, start the backend and `tools/serve-dist.py`, then wait for `/health`.

On a host with systemd it installs `lvheng-app` and `lvheng-web`. On a host without systemd (some containers) it records pid files under `/var/lib/lvheng/run` and says so in the log. That is success, not a failure.

Expected log lines include `CHECK ok java`, `SECRET generated` or `SECRET kept`, `APPLY` or `SKIP` for each SQL file, `HEALTH ok http=200 db=up redis=up version=3.9.2`, `DEPLOY ok`.

Expected last line (fields vary):

```text
LVHENG_STATUS={"tool":"deploy","result":"ok","ok":true,"exit":0,"db":"up","redis":"up","http":"up","web":"up"}
```

Decision:

- Exit 0: go to step 3.
- Exit 4 with a SQL error: fix that file or the MySQL grant, re-run the same command. Already applied files log `SKIP`.
- An existing database that already has `sys_user` and no `lv_schema_migration` rows is baselined (marked applied, not executed) so a re-run cannot drop tables. To execute migrate-class files that were never recorded, re-run with `--apply-pending`. Do not use `--apply-pending` on a database you have not backed up.
- Exit 7: run doctor (step 4) before changing anything else.

### 3. Prove health

```bash
curl -sS -D- http://127.0.0.1:8080/health
curl -sS http://127.0.0.1:8080/ | head -c 200
```

Expected: HTTP `200` and a body like:

```json
{"code":200,"msg":"操作成功","data":{"db":"up","redis":"up","ai":"not-configured","status":"up","version":"3.9.2","ok":true}}
```

`ai` is `configured` only when `HUOSHAN_API_KEY` is set. It does not affect `ok`. A degraded check returns HTTP 503, `data.ok=false`, and `db`/`redis` of `up` or `down`. The body has no passwords, connection strings, license signature, or client rows.

`/health` is anonymous because `SecurityConfig` already has `.requestMatchers("/health").permitAll()`. Nothing else was added to that allow-list.

The page is the Vue shell. Both checks use port 8080.

### 4. Self-check

```bash
sudo bash tools/deploy/doctor.sh
```

Expected: lines `CHECK pass` for java, secrets, MySQL, Redis, both ports, and `/health`. Warnings for the stock admin password and the trial license are normal on a fresh install.

- Exit 0: clean.
- Exit 21: warnings only (trial license, demo accounts, no AI key). Continue.
- Exit 20: a failure, including the stock admin password or a Druid console that is enabled with an empty password. Apply every `FIX` line, then run doctor again.

### 5. Tell the human

Open `http://<this-machine>:8080/` and sign in with `admin` and the password you just set. If they have a `.lic` file, import it on the license page. Optional: give you `HUOSHAN_API_KEY` and a DNS name.

### 6. Upgrade

Only when doctor is exit 0 or 21 and `/health` is ok. The script refuses to upgrade an unhealthy system (exit 7).

```bash
sudo bash tools/deploy/upgrade.sh --yes
```

Order: health check, `mysqldump` to `/var/lib/lvheng/backups/lvheng-<stamp>.sql`, copy the running jar and dist to `/var/lib/lvheng/releases/<stamp>/`, write `/var/lib/lvheng/rollback/manifest.json`, stop the app, apply any SQL files not yet in `lv_schema_migration`, copy the new jar (and dist if you passed one), start, health-check. If health fails, it restores that snapshot and dump and exits 10 (rollback ok) or 11 (rollback failed).

Useful flags:

```bash
sudo bash tools/deploy/upgrade.sh --yes --jar /path/to/ruoyi-admin.jar --dist /path/to/dist
sudo bash tools/deploy/upgrade.sh --yes --source /path/to/new/checkout
sudo bash tools/deploy/upgrade.sh --yes --extra-sql /path/to/hotfix.sql
```

`--extra-sql` is recorded as `extra/<filename>`. Do not edit a SQL file that is already recorded; add a new file. A checksum change is logged and skipped so a destructive script cannot run twice.

Expected last line on success: `"tool":"upgrade","ok":true,"exit":0`.

### 7. Roll back

Rolls back the last upgrade only (one generation), not an arbitrary older backup.

```bash
sudo bash tools/deploy/rollback.sh --yes
```

Expected: `ROLLBACK ok` and `LVHENG_STATUS` with `"exit":0`, then `/health` is 200 again. If there has never been an upgrade, the command exits 11 and says there is no manifest. Use `tools/backup.ps1` / a `mysqldump` from `backups/` for older copies; restoring an older dump is a human decision because it discards everything after that dump.

## Windows procedure

Run PowerShell as the account that can start MySQL and Redis. A packaged tree with `mysql\`, `redis\`, `jdk\`, and `downloads\WinSW-x64.exe` can be installed as services:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\deploy.ps1 -Yes -Service
```

Without that portable layout, the same command starts MySQL/Redis only if they are already listening (or the portable binaries exist) and then starts the jar and `serve-dist.py` as processes. If `mysql.exe` is not on PATH and not under `mysql\bin`, the script exits 3 and tells you to install MySQL 8.

Then:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\doctor.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\upgrade.ps1 -Yes
powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\rollback.ps1 -Yes
```

Expected status line is the same `LVHENG_STATUS=` JSON. Secrets are under `%ProgramData%\Lvheng\`, not in the repo. `install-services.ps1` reads that file when it builds `LVHENG_APP.xml` and injects `LVHENG_DB_PASSWORD`, `LVHENG_TOKEN_SECRET`, `LVHENG_DRUID_PASSWORD`, and `LVHENG_LICENSE_SECRET`.

Build flags: `-Build`, `-SkipBuild`, `-SkipFrontend`. SQL baseline rules match Linux (`-ApplyPending` sets the same behavior as `--apply-pending`).

## Decision points (do not improvise)

1. `/health` is not 200. Run doctor. If the backend log says the database password was rejected, re-run deploy (it re-applies the password from the secrets file). Do not paste the password into a ticket.
2. Doctor exit 21 and health is 200. Ship it. The warnings are the human's password and license, not a broken install.
3. Upgrade exit 10. The previous version is running. Do not immediately upgrade again with the same bits.
4. Upgrade exit 11. Stop and restore the backup path printed in the log. Do not run deploy against a half-restored database.
5. Port 8080 is taken by something whose `/health` is not this schema. Pass `--http-port` or stop the other process. Do not publish `127.0.0.1:18080`.
6. Need a new schema change. Add a new idempotent file under `tools/sql/` and a `migrate` line at the end of `tools/deploy/sql-manifest.txt`. Do not edit `ruoyi/sql/ry_20261117.sql` or `tools/sql/lv_law_data.sql` after the first install; those are `bootstrap` and will not be run again.

## Secrets

Generated values are hex. The files are:

- `LVHENG_DB_PASSWORD` — MySQL user `lvheng`
- `LVHENG_TOKEN_SECRET` — login token
- `LVHENG_DRUID_PASSWORD` — Druid console password (the console is disabled in `application-druid.yml`)
- `LVHENG_LICENSE_SECRET` — license HMAC key
- `HUOSHAN_API_KEY` — optional, only if the human provided it

Placeholder template (no real values): `tools/deploy/secrets.env.example`.

Never commit `secrets.env`, `db.ini`, `mysql-root.cnf`, or `mysql-app.cnf`. They are gitignored.
