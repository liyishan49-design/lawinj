# 本地生成 .exe 安装包操作手册（律衡 LawDesk 一体化版）

> 适用：阶段 4 之后的一体化安装包（Spring Boot 后端 + Vue dist + MySQL + Redis + Python OCR 侧车）
> 目标机器：Windows 10/11 x64，全新机器双击即用，无需预装 Java / Node / Python / MySQL / Redis

---

## 0. 一句话流程

```
① 准备绿色运行时（staging）→ ② 一键构建（build_all.ps1）→ ③ 编安装包（ISCC）→ ④ 双击 Lvheng-Setup.exe
```

三步命令（在 `D:\律衡` 下执行）：

```powershell
# ② 前端 dist + 后端 jar + 侧车依赖，全部落到 D:\律衡\build\out
powershell -NoProfile -ExecutionPolicy Bypass -File tools\build\build_all.ps1

# ③ 编译安装包（产物 tools\installer\output\Lvheng-Setup.exe）
& "C:\Program Files (x86)\Inno Setup 6\ISCC.exe" tools\installer\lvheng.iss

# ④ 分发
explorer tools\installer\output
```

---

## 1. 需要手动准备的绿色运行时（只准备一次）

安装包**不联网**，所有运行时必须在 `D:\律衡\tools\installer\staging\` 里提前备好。首次执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\installer\prepare-payload.ps1
```

该脚本按 `VERSIONS.txt` 钉版本下载并校验 SHA256：

| 组件 | 版本 | 落点 | 大小参考 |
| --- | --- | --- | --- |
| Temurin JDK | 17.0.12+7 | `staging\jdk\` | 303 MB |
| Python（嵌入式） | 3.12.7 amd64 | `staging\runtime\python\` | 22 MB |
| MySQL | 8.0.40 zip | `staging\mysql\` | 408 MB |
| Redis（tporadowski） | 5.0.14.1 | `staging\redis\` | 2.4 MB |
| WinSW | 2.12.0 | `staging\downloads\WinSW-x64.exe` | 18 MB |

需要能访问 `github.com` / `python.org` / `cdn.mysql.com`。若目标机离线，可在能上网的机器准备好整个 `staging\` 目录后整目录拷过来（脚本会跳过已存在且校验通过的文件）。

> `staging\_cache`（454 MB）是下载缓存，打包时不需要，可随时删除。

**OCR 侧车依赖不进 staging**：由 `build_all.ps1` 用系统 Python 执行 `pip install --target build\out\sidecar\site` 生成（约 374 MB，含 onnxruntime 与 OpenCV DLL）。

---

## 2. 构建（build_all.ps1）

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\build\build_all.ps1
```

参数：

| 参数 | 说明 |
| --- | --- |
| `-Out <dir>` | 产物目录，默认 `D:\律衡\build\out` |
| `-SkipUi` | 跳过前端（已有 `build\out\dist` 时用） |
| `-SkipBackend` | 跳过后端 |
| `-SkipSidecar` | 跳过侧车依赖拷贝/安装 |
| `-PythonExe <path>` | 指定带 pip 的 Python，默认自动探测系统 Python 3.12 |
| `-MavenRepo <dir>` | Maven 本地仓库，默认 `D:\律衡\m2repo` |
| `-Quiet` | 安静模式 |

它做三件事，产物全部落到 `build\out`：

1. **前端** `ruoyi-ui` → `npm run build:prod` → `build\out\dist`
2. **后端** `ruoyi` → `mvn -o -DskipTests package` → `build\out\ruoyi-admin.jar`
   - 打包时**临时**把 `ruoyi-admin\pom.xml` 的 `<finalName>` 改成 `ruoyi-admin-build`，构建完 `finally` 还原。
   - 原因：生产服务常驻占用 `target\ruoyi-admin.jar`，`maven-jar-plugin` 会就地覆盖，把正在跑的 JVM 的 jar 截断（2026-12-03 19:21 事故，服务直接不可用）。**任何时候都不要用默认 finalName 直接 package。**
3. **侧车** `tools\sidecar` → 拷 `ocr_server.py` / `requirements.txt` → `pip install --target build\out\sidecar\site`

成功的标志：

```
==> 3/3 完成
  dist  -> D:\律衡\build\out\dist
  jar   -> D:\律衡\build\out\ruoyi-admin.jar (91.8 MB, sha256 ...)
  侧车  -> D:\律衡\build\out\sidecar\site 就绪
  build-info.json 已写入
```

`build-info.json` 记录构建时间、机器、产物 sha256，便于追溯。

---

## 3. 编译安装包（ISCC）

前置检查（`lvheng.iss` 顶部会强制校验，缺哪项报哪项）：

- `staging\jdk\bin\java.exe`、`staging\runtime\python\python.exe`、`staging\mysql\bin\mysqld.exe`、`staging\redis\redis-server.exe`、`staging\downloads\WinSW-x64.exe`
- `build\out\ruoyi-admin.jar`（没有则回退 `ruoyi\ruoyi-admin\target\ruoyi-admin.jar`）
- `build\out\dist\index.html`（没有则回退 `ruoyi-ui\dist`）
- `build\out\sidecar\site\rapidocr_onnxruntime\__init__.py`（没有则回退 `tools\sidecar\site`）

编译：

```powershell
cd D:\律衡\tools\installer
& "C:\Program Files (x86)\Inno Setup 6\ISCC.exe" lvheng.iss
```

- 需要 Inno Setup 6（含中文语言包）；`ISCC.exe` 路径不是标准位置时用完整路径调用。
- 编译耗时约 2~3 分钟（lzma2 + 372 MB 载荷），产物：`tools\installer\output\Lvheng-Setup.exe`（约 372 MB）。
- 想换输出目录/文件名，改 `[Setup]` 的 `OutputDir` / `OutputBaseFilename`。

---

## 4. 安装包做了什么

1. 释放程序文件到 `{app}`（默认 `D:\律衡`，安装向导里可改任意路径）
2. 释放运行时：`jdk\`、`runtime\python\`、`mysql\`、`redis\`、`tools\sidecar\site\`
3. 释放 9 个迁移脚本到 `{app}\tools\sql\`（`V1__01` … `V1__09`）
4. `finalize-install.ps1`：
   - 按安装路径改写 `my.ini`、服务 XML
   - `mysqld --initialize-insecure` → 建库建账号 → 导入 `ruoyi\sql` + `tools\sql` 的基线脚本
   - 调 `tools\migrate-v1.ps1` 执行 9 个 V1 迁移/种子（用 `lv_schema_migration` 记账，重复执行自动跳过）
   - 失败会回滚并写下 `.lvheng-incomplete` 标记，便于 `release-failed-install.ps1` 清理

首次启动顺序（`tools\start-all.ps1`，端口冲突会先报再动）：

```
MySQL(:3306) → 首次初始化(migrate-v1) → Redis(:6379) → OCR 侧车(:18083) → 后端(:18080) → 页面(:8080)
```

就绪后自动打开 `http://localhost:8080`。

---

## 5. 数据保全（卸载 / 覆盖升级）

**卸载只删程序文件，绝不删数据。** `[UninstallDelete]` 里只列出：

- `{app}\logs`
- `{app}\data\ocr\pages`、`{app}\data\ocr\tmp`

明确**不在**删除清单里（注释写死在 iss 中）：

- `{app}\mysql\data` —— 全部业务数据
- `{app}\data\files` —— 已上传案卷原件
- `{app}\upload` —— 附件
- `{app}\config\*.ini` —— 数据库口令与端口配置
- `%ProgramData%\Lvheng` —— 密钥

覆盖升级（同一 `AppId` 直接装新版本）同样保留上述目录；卸载时会弹框说明这一点。

需要彻底清空时手工删除：先 `停止律衡.cmd`，再删 `mysql\data` 与 `data\files`。

---

## 6. 常见问题

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `ISCC` 报「缺少前端 dist」 | 没跑 `build_all.ps1` | 先执行第 2 步 |
| `ISCC` 报「缺少 OCR 侧车依赖」 | 侧车 `pip --target` 未完成 | `build_all.ps1 -SkipUi -SkipBackend` 只补侧车 |
| `mvn package` 报 `Unable to rename ... .jar.original` | 生产服务占用了默认 finalName 的 jar | 用 `build_all.ps1`（已内置临时 finalName） |
| `mvn` 报离线模式下找不到 `spring-boot-dependencies` | 没带 `-Dmaven.repo.local`，落到了空的 `~\.m2` | 用 `build_all.ps1`（已默认 `D:\律衡\m2repo`）；不要用数组 splat 调 mvn.cmd，实测会丢参数 |
| 安装后页面打不开，18083 无响应 | OCR 侧车未起 | 看 `logs\ocr.err.log`；确认 `tools\sidecar\site` 存在 |
| 提示「解析失败，请确认 OCR 侧车已启动」 | 侧车没起或端口被占 | 双击 `启动律衡.cmd`，或 `powershell -File tools\start-sidecar.ps1` |
| 卸载后数据没了 | 手工删过 `mysql\data` | 从备份恢复（`tools\backup` 每日备份） |

排障命令：

```powershell
curl http://127.0.0.1:18080/health      # 后端 + 库 + Redis
curl http://127.0.0.1:18083/health      # OCR 侧车（ocr:true 表示模型已加载）
powershell -File tools\installer\status-services.ps1
Get-Content logs\ocr.err.log -Tail 20
```

---

## 7. 本轮新增/修改脚本清单

**新增**

- `tools\build\build_all.ps1` —— 一键全量构建（前端 + 后端 + 侧车依赖）
- `tools\sidecar\ocr_server.py` —— OCR 侧车（标准库 HTTP，`/health` `/api/ocr/pdf` `/api/ocr/image` `/api/pdf/split` `/shutdown`）
- `tools\sidecar\requirements.txt` —— 钉版本依赖（ASCII-only，pip 在 Windows 按 ANSI 代码页读取）
- `tools\start-sidecar.ps1` —— 侧车启动（端口自适应、健康轮询、写 `runtime\ocr.port`）
- `tools\stop-sidecar.ps1` —— 侧车优雅停止（`POST /shutdown` → 15s 宽限 → 兜底强杀）
- `tools\migrate-v1.ps1` —— V1__01~09 幂等迁移（`lv_schema_migration` 记账 + SHA256 校验）
- `docs\BUILD_INSTALLER.md` —— 本手册

**修改**

- `tools\start-all.ps1` —— 端口预检（非本平台进程占用关键端口直接退出）+ 五段顺序 + 首次迁移 + 侧车纳入
- `tools\stop-all.ps1` —— 逆序优雅停机（Redis `shutdown nosave`、MySQL `mysqladmin shutdown`，超时才兜底强杀）
- `tools\installer\lvheng.iss` —— 产物源切换 `build\out`（带回退）、侧车与 V1 SQL 打包、`[UninstallDelete]` 白名单、卸载提示
- `tools\installer\finalize-install.ps1` —— 基线 SQL 导入后自动执行 `migrate-v1.ps1`
- `ruoyi\...\application.yml` —— `lvheng.file.root`、`lvheng.ocr.base-url`、`lvheng.ocr.timeout-seconds`
- `ruoyi\...\LvOcrService.java`（新增）+ `LvCaseFileController`（`POST /lv/file/{id}/ocr`、`GET /lv/file/ocr/status`）+ `LvEvidenceMapper`（`updateDocOcr`、`deletePagesByDoc`）
- `ruoyi-ui\src\views\lvheng\evidence\Files.vue` —— 「解析」按钮接侧车
- `ruoyi-ui\src\api\lvheng\evidence.js` —— `ocrCaseFile`、`caseFileOcrStatus`

---

## 8. 已验证（2026-12-03）

- `build_all.ps1` 全量：前端 BUILD 成功、后端 BUILD SUCCESS、jar 91.8 MB
- `ISCC lvheng.iss`：`Successful compile (157.6 sec)`，产出 `Lvheng-Setup.exe` 372 MB
- `migrate-v1.ps1`：首次 9 个脚本各约 1 秒全 OK；二次执行全部「已应用（checksum 一致）」
- OCR 侧车：文字层直取、空白页自动转 OCR、`/api/ocr/image` 中文识别正确（「律衡」「法务工作台」「证据目录与精算」）
- 后端 `POST /lv/file/{id}/ocr`：上传 PDF → 解析 2 页 → `lv_evidence_page` 落 text（22/4 字）→ `ocr_status=done`
- `start-all.ps1` 幂等：五段全部「已在运行」时正确跳过并提示访问地址
- `stop-sidecar.ps1` + `start-sidecar.ps1`：优雅停止 → 重新拉起（pid 变化，端口复用）
