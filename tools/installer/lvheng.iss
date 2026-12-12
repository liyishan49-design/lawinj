; 律衡 LawDesk installer (Inno Setup 6).
; 不打包 tools\service\LVHENG_APP.xml。开发机上那份文件可能是 skip-worktree，里面有真密钥。
; 安装包只带 .example，安装时把 __LVHENG_ROOT__ 换成实际安装目录，密钥写到 %ProgramData%\Lvheng\secrets.env。
; 页面端口 8080，后端 127.0.0.1:18080。编译步骤见 BUILD.md。

#define AppName "LawinJ"
#define AppVersion "3.9.2"
#define Repo "..\.."
#define Staging "staging"

#ifnexist "staging\jdk\bin\java.exe"
  #error "缺少 staging\jdk。请先运行 powershell -File tools\installer\prepare-payload.ps1 （见 BUILD.md）。不要把 JDK 提交进 git。"
#endif
#ifnexist "staging\runtime\python\python.exe"
  #error "缺少 staging\runtime\python\python.exe。请先运行 tools\installer\prepare-payload.ps1。"
#endif
#ifnexist "staging\runtime\python\pythonw.exe"
  #error "缺少 staging\runtime\python\pythonw.exe。请先运行 tools\installer\prepare-payload.ps1。"
#endif
#ifnexist "staging\mysql\bin\mysqld.exe"
  #error "缺少 staging\mysql。请先运行 tools\installer\prepare-payload.ps1。"
#endif
#ifnexist "staging\redis\redis-server.exe"
  #error "缺少 staging\redis\redis-server.exe。请先运行 tools\installer\prepare-payload.ps1。"
#endif
#ifnexist "staging\downloads\WinSW-x64.exe"
  #error "缺少 staging\downloads\WinSW-x64.exe。请先运行 tools\installer\prepare-payload.ps1。"
#endif
; 阶段 4：产物统一由 tools\build\build_all.ps1 落到 build\out。
; 优先用 build\out（带 V1 迁移、侧车依赖、临时 finalName 打包出来的 jar），
; 没有就退回旧的 target\ruoyi-admin.jar / ruoyi-ui\dist，保证老流程还能编。
#ifexist "..\..\build\out\ruoyi-admin.jar"
  #define JarSource "..\..\build\out\ruoyi-admin.jar"
#else
  #define JarSource "..\..\ruoyi\ruoyi-admin\target\ruoyi-admin.jar"
#endif
#ifexist "..\..\build\out\dist\index.html"
  #define DistSource "..\..\build\out\dist"
#else
  #define DistSource "..\..\ruoyi-ui\dist"
#endif
#ifnexist JarSource
  #error "缺少 ruoyi-admin.jar。先跑 tools\build\build_all.ps1（或手工 mvn -DskipTests package）。"
#endif
#ifnexist DistSource + "\index.html"
  #error "缺少前端 dist。先跑 tools\build\build_all.ps1（或手工 npm run build:prod）。"
#endif
; OCR 侧车依赖（RapidOCR + PyMuPDF）由 build_all.ps1 的 pip --target 产出
#ifexist "..\..\build\out\sidecar\site\rapidocr_onnxruntime\__init__.py"
  #define SidecarSite "..\..\build\out\sidecar\site"
#else
  #define SidecarSite "..\..\tools\sidecar\site"
#endif
#ifnexist SidecarSite + "\rapidocr_onnxruntime\__init__.py"
  #error "缺少 OCR 侧车依赖。先跑 tools\build\build_all.ps1（会 pip install --target build\out\sidecar\site）。"
#endif

; 桌面客户端（WinForms + WebView2）：WebView2 的用户数据目录不支持中文路径，
; 因此客户端固定安装到 <系统盘>:\LawDeskClient，与主程序目录解耦。
#ifexist "..\..\client\dist\律衡客户端.exe"
  #define ClientSource "..\..\client\dist"
#else
  #define ClientSource "..\..\client\运行"
#endif
#ifnexist ClientSource + "\律衡客户端.exe"
  #error "缺少桌面客户端。先跑 client\build-client.ps1，确认 client\dist\律衡客户端.exe 存在。"
#endif

[Setup]
AppId={{8F4E2A11-6C0B-4B7E-9A21-6F0B1C4D8E90}
AppName={#AppName}
AppVersion={#AppVersion}
AppPublisher=LawinJ
DefaultDirName={sd}\LawinJ
DefaultGroupName={#AppName}
DisableProgramGroupPage=no
OutputDir=output
OutputBaseFilename=Lvheng-Setup
Compression=lzma2
SolidCompression=yes
ArchitecturesInstallIn64BitMode=x64compatible
PrivilegesRequired=admin
SetupLogging=yes

[Files]
Source: "{#JarSource}"; DestDir: "{app}\ruoyi\ruoyi-admin\target"; DestName: "ruoyi-admin.jar"; Flags: ignoreversion
; dist 是前端构建产物，文件名随构建变化，不能逐个写死。排除常见密钥文件名。
Source: "{#DistSource}\*"; DestDir: "{app}\ruoyi-ui\dist"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "secrets.env,secrets.ini,db.ini,mysql-root.cnf,mysql-app.cnf,*.pem,*.key"
Source: "{#Repo}\tools\serve-dist.py"; DestDir: "{app}\tools"; Flags: ignoreversion
; 只打包模板。目标机器上的 LVHENG_APP.xml / LVHENG_WEB.xml 由模板复制而来，安装时再替换路径。
Source: "{#Repo}\tools\service\LVHENG_APP.xml.example"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\LVHENG_APP.xml.example"; DestDir: "{app}\tools\service"; DestName: "LVHENG_APP.xml"; Flags: ignoreversion
Source: "{#Repo}\tools\service\LVHENG_WEB.xml.example"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\LVHENG_WEB.xml.example"; DestDir: "{app}\tools\service"; DestName: "LVHENG_WEB.xml"; Flags: ignoreversion
Source: "{#Repo}\tools\service\_elevate-install.ps1"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\compile-backend-as-admin.ps1"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\install-services.ps1"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\repair-backend-bind.ps1"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\start-services.ps1"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\status-services.ps1"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\uninstall-services.ps1"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\compile-backend-as-admin.cmd"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\卸载服务-右键以管理员运行.cmd"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\启动服务-右键以管理员运行.cmd"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\service\安装服务-右键以管理员运行.cmd"; DestDir: "{app}\tools\service"; Flags: ignoreversion
Source: "{#Repo}\tools\start-all.ps1"; DestDir: "{app}\tools"; Flags: ignoreversion
Source: "{#Repo}\tools\start-backend.ps1"; DestDir: "{app}\tools"; Flags: ignoreversion
Source: "{#Repo}\tools\stop-all.ps1"; DestDir: "{app}\tools"; Flags: ignoreversion
Source: "{#Repo}\tools\stop-backend.ps1"; DestDir: "{app}\tools"; Flags: ignoreversion
Source: "{#Repo}\tools\installer\finalize-install.ps1"; DestDir: "{app}\tools\installer"; Flags: ignoreversion
Source: "{#Repo}\tools\installer\release-failed-install.ps1"; DestDir: "{app}\tools\installer"; Flags: ignoreversion
Source: "{#Repo}\tools\installer\BUILD.md"; DestDir: "{app}\tools\installer"; Flags: ignoreversion
Source: "{#Repo}\tools\deploy\windows\deploy.ps1"; DestDir: "{app}\tools\deploy\windows"; Flags: ignoreversion
Source: "{#Repo}\tools\deploy\windows\doctor.ps1"; DestDir: "{app}\tools\deploy\windows"; Flags: ignoreversion
Source: "{#Repo}\tools\deploy\windows\lib.ps1"; DestDir: "{app}\tools\deploy\windows"; Flags: ignoreversion
Source: "{#Repo}\tools\deploy\windows\rollback.ps1"; DestDir: "{app}\tools\deploy\windows"; Flags: ignoreversion
Source: "{#Repo}\tools\deploy\windows\upgrade.ps1"; DestDir: "{app}\tools\deploy\windows"; Flags: ignoreversion
Source: "{#Repo}\tools\deploy\secrets.env.example"; DestDir: "{app}\tools\deploy"; Flags: ignoreversion
Source: "{#Repo}\tools\deploy\sql-manifest.txt"; DestDir: "{app}\tools\deploy"; Flags: ignoreversion
; ---- OCR 侧车（阶段 4）：启动器与依赖 ----
Source: "{#Repo}\tools\start-sidecar.ps1"; DestDir: "{app}\tools"; Flags: ignoreversion
Source: "{#Repo}\tools\stop-sidecar.ps1"; DestDir: "{app}\tools"; Flags: ignoreversion
Source: "{#Repo}\tools\migrate-v1.ps1"; DestDir: "{app}\tools"; Flags: ignoreversion
Source: "{#Repo}\tools\sidecar\ocr_server.py"; DestDir: "{app}\tools\sidecar"; Flags: ignoreversion
Source: "{#Repo}\tools\sidecar\export_annotated_docx.py"; DestDir: "{app}\tools\sidecar"; Flags: ignoreversion
Source: "{#Repo}\tools\sidecar\requirements.txt"; DestDir: "{app}\tools\sidecar"; Flags: ignoreversion
Source: "{#SidecarSite}\*"; DestDir: "{app}\tools\sidecar\site"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "*.pyc,__pycache__\*,secrets.env,secrets.ini,db.ini,*.pem,*.key"
Source: "{#Repo}\config\db.ini.example"; DestDir: "{app}\config"; Flags: ignoreversion
Source: "{#Repo}\启动律衡.cmd"; DestDir: "{app}"; Flags: ignoreversion
Source: "{#Repo}\停止律衡.cmd"; DestDir: "{app}"; Flags: ignoreversion
Source: "{#Repo}\docs\AI-DEPLOY.md"; DestDir: "{app}\docs"; Flags: ignoreversion
Source: "{#Repo}\docs\AI-DEPLOY-zh.md"; DestDir: "{app}\docs"; Flags: ignoreversion
Source: "{#Repo}\docs\TROUBLESHOOTING.md"; DestDir: "{app}\docs"; Flags: ignoreversion
; 运行时来自 gitignore 的 staging，不来自工作区里可能带密钥或旧数据的目录。
Source: "{#Staging}\jdk\*"; DestDir: "{app}\jdk"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "*.pdb,*-debug.dll,secrets.env,secrets.ini,db.ini,mysql-root.cnf,mysql-app.cnf,*.pem,*.key"
Source: "{#Staging}\runtime\python\*"; DestDir: "{app}\runtime\python"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "secrets.env,secrets.ini,db.ini,*.pem,*.key"
Source: "{#Staging}\mysql\*"; DestDir: "{app}\mysql"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "*.pdb,*-debug.dll,*.lib,secrets.env,secrets.ini,db.ini,mysql-root.cnf,mysql-app.cnf,*.pem,*.key"
Source: "{#Staging}\redis\*"; DestDir: "{app}\redis"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "*.pdb,secrets.env,db.ini,*.pem,*.key"
Source: "{#Staging}\downloads\WinSW-x64.exe"; DestDir: "{app}\downloads"; Flags: ignoreversion
Source: "{#Repo}\ruoyi\sql\ry_20261117.sql"; DestDir: "{app}\ruoyi\sql"; Flags: ignoreversion
Source: "{#Repo}\ruoyi\sql\quartz.sql"; DestDir: "{app}\ruoyi\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_business_tables.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_law_column_width.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_law_data.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_init_users.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_init_users_viewer.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_roles.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch2.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch3.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch4.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch5.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch6.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch7.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch8.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch9.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_order.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_org_finance.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_presence.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_approval.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_delegate.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_seal_use.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_client.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_license.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_license_menu.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_soft_delete_docno_org.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch10.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_menus_patch11.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_case_ledger.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\lv_deadline_assignee.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
; ---- 阶段 1~3 的库结构/种子（幂等；tools\migrate-v1.ps1 按 lv_schema_migration 记账） ----
Source: "{#Repo}\tools\sql\V1__01_case_core.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__02_evidence.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__03_case_links.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__04_knowledge.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__05_menus.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__06_seed_lvcheng.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__07_kb_evolution.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__08_seed_kb.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__09_seed_kb_evolution.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__10_kb_sync.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__11_rename_spc_kb.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__12_kb_self_heal.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__13_clean_demo_dept.sql"; DestDir: "{app}\tools\sql"
Source: "{#Repo}\tools\sql\V1__14_extract_setting.sql"; DestDir: "{app}\tools\sql"
Source: "{#Repo}\tools\sql\V1__15_menu_fix.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__16_conflict_check.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__17_evidence_cross_exam.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__18_judicial_calc.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__19_clause_library.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
Source: "{#Repo}\tools\sql\V1__20_retainer_and_archive.sql"; DestDir: "{app}\tools\sql"; Flags: ignoreversion
; 桌面客户端（固定装到纯英文路径，见文件头 ClientSource 说明）
Source: "{#ClientSource}\*"; DestDir: "{sd}\LawDeskClient"; Excludes: "*.cer,*.pdb,*.log"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#Repo}\tools\installer\install-marker.txt"; DestDir: "{app}\tools\installer"; Flags: ignoreversion; AfterInstall: RecordFinalizeResult
; 代码签名证书：安装时自动装进本机信任存储，客户端 exe 显示真实发布者，无需手工装证书。
Source: "{#Repo}\tools\signing\LvhengCodeSigning.cer"; DestDir: "{app}\signing"; Flags: ignoreversion

[Icons]
Name: "{group}\打开 LawinJ"; Filename: "{win}\explorer.exe"; Parameters: "http://127.0.0.1:8080"
Name: "{group}\安装 Windows 服务"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -NoExit -File ""{app}\tools\service\install-services.ps1"""; WorkingDir: "{app}"

Name: "{group}\LawinJ"; Filename: "{sd}\LawDeskClient\律衡客户端.exe"; WorkingDir: "{sd}\LawDeskClient"
Name: "{autodesktop}\LawinJ"; Filename: "{sd}\LawDeskClient\律衡客户端.exe"; WorkingDir: "{sd}\LawDeskClient"
[Run]
Filename: "{win}\explorer.exe"; Parameters: "http://127.0.0.1:8080"; Description: "打开 LawinJ（仅端口 8080；后端在 127.0.0.1:18080）"; Flags: postinstall nowait skipifsilent unchecked shellexec
; 静默把签名证书装进「受信任的根」与「受信任的发布者」（安装程序已是管理员权限）
Filename: "{sys}\certutil.exe"; Parameters: "-addstore -f Root ""{app}\signing\LvhengCodeSigning.cer"""; Flags: runhidden waituntilterminated
Filename: "{sys}\certutil.exe"; Parameters: "-addstore -f TrustedPublisher ""{app}\signing\LvhengCodeSigning.cer"""; Flags: runhidden waituntilterminated

[UninstallDelete]
; ============================================================================
; 数据保全（硬约束）：卸载与覆盖升级都不得删除用户数据。
; 因此这里只清「可再生的运行期垃圾」：日志、OCR 临时页图。
; 明确不列（即使将来有人想加也不行）：
;   {app}\mysql\data        本地数据库（案件、证据、口径、台账全在里面）
;   {app}\data\files        已上传的案卷原件
;   {app}\upload             后端上传目录
;   {app}\config\*.ini      用户配置（端口、连接信息）
;   {app}\redis\*.rdb       缓存快照（可丢弃，但留着也无害）
; Inno 的卸载只删「安装清单里的文件」，本来就不会碰上面这些；这一段是显式声明 + 兜底。
; ============================================================================
Type: filesandordirs; Name: "{app}\logs"
Type: filesandordirs; Name: "{app}\data\ocr\pages"
Type: filesandordirs; Name: "{app}\data\ocr\tmp"

[Messages]
FinishedLabel=安装完成。对外只使用 http://本机:8080 ，后端是 127.0.0.1:18080。本机密钥在 %ProgramData%\Lvheng\secrets.env（安装时生成，不在安装包里）。若已有 LawinJ 服务在运行，开始菜单里的「安装 Windows 服务」会先询问，不会直接拆掉。

[Code]
var
  FinalizeCode: Integer;
  KeptLog: String;
  HadMysqlData: Boolean;

function CopyFileW(lpExistingFileName, lpNewFileName: String; bFailIfExists: Boolean): Boolean;
  external 'CopyFileW@kernel32.dll stdcall';

procedure RecordFinalizeResult;
var
  ResultCode: Integer;
  Params: String;
begin
  { AfterInstall must not RaiseException. Inno Setup 6.7.4 turns that into
    "Internal error: Expression error", suppresses the dialog, and still
    commits icons and the uninstall key ("Installation process succeeded"). }
  FinalizeCode := 0;
  Params := ExpandConstant('-NoProfile -ExecutionPolicy Bypass -File "{app}\tools\installer\finalize-install.ps1" -AppDir "{app}"');
  if not Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'), Params, ExpandConstant('{app}'), SW_SHOWNORMAL, ewWaitUntilTerminated, ResultCode) then
    ResultCode := 1;
  if ResultCode <> 0 then
    FinalizeCode := ResultCode;
end;

procedure ReleaseFailedInstall;
var
  ResultCode: Integer;
  Params, Script, Staged: String;
begin
  Script := ExpandConstant('{app}\tools\installer\release-failed-install.ps1');
  Staged := ExpandConstant('{tmp}\release-failed-install.ps1');
  if FileExists(Script) then
    FileCopy(Script, Staged, False);
  Params := ExpandConstant('-NoProfile -ExecutionPolicy Bypass -File "{app}\tools\installer\release-failed-install.ps1" -AppDir "{app}" -MoveNewData');
  if not Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'), Params, ExpandConstant('{app}'), SW_HIDE, ewWaitUntilTerminated, ResultCode) then
    Log('release-failed-install.ps1 did not start')
  else
    Log('release-failed-install.ps1 exit code ' + IntToStr(ResultCode));
end;

procedure RemoveAbandonedInstallDir;
var
  ResultCode: Integer;
  Params, Staged: String;
begin
  // The uninstaller deletes the copy under {app}. The staged copy removes
  // logs, my.ini and redis-service.conf, which Inno did not install, and
  // then the directory when those are all that remain. A normal uninstall
  // never calls this, so an existing install keeps its logs.
  Staged := ExpandConstant('{tmp}\release-failed-install.ps1');
  if not FileExists(Staged) then
  begin
    Log('staged release script missing; leftover directory was not removed');
    Exit;
  end;
  Params := ExpandConstant('-NoProfile -ExecutionPolicy Bypass -File "{tmp}\release-failed-install.ps1" -AppDir "{app}" -MoveNewData -RemoveInstallDir');
  if not Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'), Params, ExpandConstant('{tmp}'), SW_HIDE, ewWaitUntilTerminated, ResultCode) then
    Log('could not remove leftover install directory')
  else
    Log('remove leftover install directory exit code ' + IntToStr(ResultCode));
end;

procedure PreserveFinalizeLog;
var
  Src, DestDir, Dest: String;
begin
  KeptLog := ExpandConstant('{commonappdata}\Lvheng\logs\finalize-install.log');
  Src := ExpandConstant('{app}\logs\finalize-install.log');
  if not FileExists(Src) then
    Exit;
  DestDir := ExpandConstant('{commonappdata}\Lvheng\logs');
  ForceDirectories(DestDir);
  Dest := DestDir + '\finalize-install.log';
  if CopyFileW(Src, Dest, False) then
    KeptLog := Dest
  else
    KeptLog := Src;
end;

procedure CurStepChanged(CurStep: TSetupStep);
var
  UninstallCode: Integer;
  Uninstaller: String;
begin
  if CurStep = ssInstall then
    HadMysqlData := DirExists(ExpandConstant('{app}\mysql\data\mysql')) and
      not FileExists(ExpandConstant('{app}\mysql\data\.lvheng-incomplete'));
  if (CurStep <> ssPostInstall) or (FinalizeCode = 0) then
    Exit;
  PreserveFinalizeLog;
  Log('finalize-install.ps1 failed with exit code ' + IntToStr(FinalizeCode));
  if HadMysqlData then
  begin
    { This folder already had a database. The generated uninstaller would
      delete the program files of that install. It would not delete
      mysql\data or %ProgramData%\Lvheng, but removing the binaries of a
      working tree is worse than leaving them. }
    Log('existing database: not stopping processes and not running the uninstaller');
    if not WizardSilent then
      MsgBox('安装收尾失败（退出码 ' + IntToStr(FinalizeCode) + '）。' + #13#10 +
        '这个目录里原来就有 MySQL 数据，因此没有运行卸载程序。' + #13#10 +
        'mysql\data 和 %ProgramData%\Lvheng 里的密钥都没有删除。' + #13#10 +
        '日志：' + KeptLog, mbError, MB_OK);
  end
  else
  begin
    ReleaseFailedInstall;
    Uninstaller := ExpandConstant('{uninstallexe}');
    if FileExists(Uninstaller) then
    begin
      if not Exec(Uninstaller, '/VERYSILENT /SUPPRESSMSGBOXES /NORESTART', '', SW_HIDE, ewWaitUntilTerminated, UninstallCode) then
        Log('could not start uninstaller')
      else
        Log('uninstaller exit code ' + IntToStr(UninstallCode));
    end
    else
      Log('uninstaller missing: ' + Uninstaller);
    RemoveAbandonedInstallDir;
    if not WizardSilent then
      MsgBox('安装收尾失败（退出码 ' + IntToStr(FinalizeCode) + '）。' + #13#10 +
        '已停掉本目录里本次拉起的进程和服务，并撤销程序文件、开始菜单和“已安装”登记。' + #13#10 +
        '若目录里只剩下这次生成的日志和配置，安装目录也已删掉。' + #13#10 +
        '其他目录的数据库和服务没有动。若这次新建了 mysql\data，已挪到 %ProgramData%\Lvheng\data-incomplete，没有删除。' + #13#10 +
        '已有的 %ProgramData%\Lvheng 密钥也不会删。' + #13#10 +
        '日志：' + KeptLog, mbError, MB_OK);
  end;
end;

procedure CurPageChanged(CurPageID: Integer);
begin
  if (CurPageID = wpFinished) and (FinalizeCode <> 0) then
  begin
    WizardForm.FinishedHeadingLabel.Caption := '安装没有完成';
    WizardForm.FinishedLabel.Caption :=
      '收尾失败（退出码 ' + IntToStr(FinalizeCode) + '）。日志：' + KeptLog;
    WizardForm.RunList.Visible := False;
  end;
end;

function GetCustomSetupExitCode: Integer;
begin
  if FinalizeCode = 0 then
    Result := 0
  else
    Result := 4;
end;

{ 卸载时把「数据没删」说清楚，并给出备份位置；静默卸载不弹框。 }
procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  DataDb, DataFiles: String;
begin
  if CurUninstallStep <> usUninstall then
    Exit;
  DataDb := ExpandConstant('{app}\mysql\data');
  DataFiles := ExpandConstant('{app}\data\files');
  if WizardSilent then
  begin
    Log('uninstall: kept ' + DataDb + ' and ' + DataFiles);
    Exit;
  end;
  MsgBox('卸载会删除程序文件，但不会删除你的数据。' + #13#10 + #13#10 +
    '保留位置：' + #13#10 +
    '  数据库：' + DataDb + #13#10 +
    '  案卷原件：' + DataFiles + #13#10 +
    '  密钥与配置：%ProgramData%\Lvheng' + #13#10 + #13#10 +
    '如果确定不再需要，请手工删除以上目录；覆盖升级时它们同样会被保留。',
    mbInformation, MB_OK);
end;
