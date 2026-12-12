#!/bin/bash
# Read-only self-check. Prints a concrete fix for every failure or warning.
#   sudo bash tools/deploy/doctor.sh
# Exit 0 all pass, 21 warnings only, 20 at least one failure, 2 environment.
set -uo pipefail
LV_TOOL=doctor
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lib.sh"
lv_escalate "$@"
lv_defaults
FAILS=0
WARNS=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --state-dir) STATE_DIR="$2"; shift 2 ;;
    --secrets-dir) SECRETS_DIR="$2"; shift 2 ;;
    --http-port) HTTP_PORT="$2"; shift 2 ;;
    -h|--help)
      echo "Usage: sudo bash tools/deploy/doctor.sh [--state-dir DIR]"
      exit 0
      ;;
    *) echo "unknown argument: $1" >&2; exit 1 ;;
  esac
done

lv_prepare_dirs
lv_discover_tools

pass() { lv_log "CHECK pass $*"; }
fail() { lv_log "CHECK fail $*"; FAILS=$((FAILS + 1)); }
warn() { lv_log "CHECK warn $*"; WARNS=$((WARNS + 1)); }
fix() { lv_log "FIX $*"; }

if ! command -v java >/dev/null 2>&1; then
  fail "java missing"
  fix "install OpenJDK 17 or newer, then re-run: sudo bash tools/deploy/deploy.sh --yes"
else
  major="$(lv_java_major)"
  if [[ -z "$major" || "$major" -lt 17 ]]; then
    fail "java major is '${major:-unknown}'"
    fix "install OpenJDK 17+ and make sure 'java -version' reports 17 or newer"
  else
    pass "java $major"
  fi
fi

mem="$(lv_mem_mb || true)"
if [[ -n "$mem" && "$mem" -lt 1024 ]]; then
  fail "memory ${mem}MB"
  fix "give this machine at least 2GB RAM"
elif [[ -n "$mem" && "$mem" -lt 2048 ]]; then
  warn "memory ${mem}MB is under 2048MB"
  fix "2GB or more is the comfortable size for the Spring Boot process"
else
  pass "memory ${mem:-unknown}MB"
fi

disk="$(lv_disk_free_mb "$STATE_DIR" || true)"
if [[ -n "$disk" && "$disk" -lt 1024 ]]; then
  fail "disk free ${disk}MB on $STATE_DIR"
  fix "free at least 2GB on the volume that holds $STATE_DIR"
else
  pass "disk free ${disk:-unknown}MB"
fi

if lv_systemd_ok; then
  pass "systemd is available for lvheng-app and lvheng-web"
  for unit in lvheng-app lvheng-web; do
    if systemctl is-active --quiet "$unit"; then
      pass "service $unit active"
    else
      warn "service $unit is not active"
      fix "sudo systemctl restart $unit && sudo systemctl status $unit --no-pager"
    fi
  done
else
  warn "systemd is not running; processes are supervised by pid files under $STATE_DIR/run"
  fix "on a normal server, boot with systemd so a crash restarts. Here, re-run: sudo bash tools/deploy/deploy.sh --yes --restart"
fi

if [[ ! -f "$SECRETS_FILE" ]]; then
  fail "secrets file missing: $SECRETS_FILE"
  fix "sudo bash tools/deploy/deploy.sh --yes   (it generates secrets outside the git repo)"
else
  perm="$(stat -c '%a' "$SECRETS_FILE")"
  other="${perm: -1}"
  if [[ "$other" != "0" ]]; then
    fail "secrets file mode is $perm (others can read it)"
    fix "chmod 600 $SECRETS_FILE"
  else
    pass "secrets file mode $perm"
  fi
  for key in LVHENG_DB_PASSWORD LVHENG_TOKEN_SECRET LVHENG_DRUID_PASSWORD LVHENG_LICENSE_SECRET; do
    if [[ -n "$(lv_read_key "$key")" ]]; then
      pass "secret $key is set"
    else
      fail "secret $key is empty"
      fix "delete the empty line for $key in $SECRETS_FILE and re-run deploy.sh --yes so a new value is generated"
    fi
  done
  if [[ -n "$(lv_read_key HUOSHAN_API_KEY)" ]]; then
    pass "HUOSHAN_API_KEY is set (AI calls enabled)"
  else
    warn "HUOSHAN_API_KEY is empty, so contract AI stays not-configured"
    fix "ask the human for the model key, add HUOSHAN_API_KEY=... to $SECRETS_FILE, then sudo bash tools/deploy/deploy.sh --yes --restart"
  fi
fi

if lv_mysql_alive; then
  pass "mysql accepts connections"
else
  fail "mysql is not accepting connections on the local socket"
  fix "sudo service mysql start    or    sudo systemctl start mysql"
fi

if lv_redis_alive; then
  pass "redis PING"
  bind="$(redis-cli -h 127.0.0.1 CONFIG GET bind 2>/dev/null | awk 'NR==2 { print }' || true)"
  bad_bind=0
  for token in $bind; do
    token="${token#-}"
    case "$token" in
      ''|127.0.0.1|localhost|::1) ;;
      *) bad_bind=1 ;;
    esac
  done
  if [[ "$bad_bind" == "1" ]]; then
    warn "redis bind is '$bind'"
    fix "bind Redis to 127.0.0.1 in redis.conf and restart it. Do not expose 6379 to the internet."
  else
    pass "redis bind is loopback only"
  fi
else
  fail "redis did not answer PING on 127.0.0.1:6379"
  fix "sudo service redis-server start    or    redis-server --bind 127.0.0.1 --port 6379 --daemonize yes --protected-mode yes"
fi

if lv_mysql_alive && [[ -f "$ROOT_CNF" ]]; then
  if mysql_root --batch -e "SELECT 1" >/dev/null 2>&1; then
    pass "mysql root login"
    db_exists="$(mysql_root --batch --skip-column-names -e "SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='${DB_NAME}'" || true)"
    if [[ -z "$db_exists" ]]; then
      fail "database $DB_NAME does not exist"
      fix "sudo bash tools/deploy/deploy.sh --yes"
    else
      pass "database $DB_NAME exists"
      if [[ -f "$APP_CNF" ]] && mysql --defaults-extra-file="$APP_CNF" --connect-timeout=10 --batch -e "SELECT 1" >/dev/null 2>&1; then
        pass "app user can log in over TCP"
      else
        fail "app user cannot log in over TCP"
        fix "sudo bash tools/deploy/deploy.sh --yes   (it re-applies the password from $SECRETS_FILE)"
      fi
      tables="$(mysql_root --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${DB_NAME}'" || echo 0)"
      if [[ "${tables:-0}" -lt 10 ]]; then
        fail "database $DB_NAME has only ${tables:-0} tables"
        fix "sudo bash tools/deploy/deploy.sh --yes   (fresh databases get the SQL manifest; existing ones are baselined)"
      else
        pass "database tables=$tables"
      fi
      applied="$(mysql_root --batch --skip-column-names -e "SELECT COUNT(*) FROM \`${DB_NAME}\`.lv_schema_migration" 2>/dev/null || echo missing)"
      manifest_n="$(grep -cE '^(bootstrap|migrate) ' "$MANIFEST" || true)"
      if [[ "$applied" == "missing" ]]; then
        warn "migration table lv_schema_migration is missing"
        fix "sudo bash tools/deploy/deploy.sh --yes"
      elif [[ "$applied" -lt "$manifest_n" ]]; then
        warn "applied migrations $applied < manifest $manifest_n"
        fix "sudo bash tools/deploy/deploy.sh --yes    (only unrecorded files run; destructive files are not repeated)"
      else
        pass "migrations applied=$applied manifest=$manifest_n"
      fi
      # License. Do not select sig or raw_text.
      lic="$(mysql_root --batch --skip-column-names "$DB_NAME" -e "SELECT IFNULL(edition,''), IFNULL(expire,''), IFNULL(seats,0), IFNULL(customer,'') FROM lv_license WHERE id=1" 2>/dev/null || true)"
      trial="$(mysql_root --batch --skip-column-names "$DB_NAME" -e "SELECT config_value FROM sys_config WHERE config_key='lv.license.trial_start' LIMIT 1" 2>/dev/null || true)"
      if [[ -n "$lic" ]]; then
        pass "license row present ($lic)"
        exp="$(printf '%s' "$lic" | awk '{print $2}')"
        today="$(date +%F)"
        if [[ -n "$exp" && "$exp" < "$today" ]]; then
          warn "license expire $exp is before today; the app is read-only"
          fix "ask the human for a new .lic file and import it in the license page. The signing key is LVHENG_LICENSE_SECRET in $SECRETS_FILE (do not print it)."
        fi
      elif [[ -n "$trial" ]]; then
        pass "no license file; trial started at $trial"
        warn "trial mode (30 days, 3 seats) until a license file is imported"
        fix "ask the human for the firm's .lic file. Until then the system runs as a trial."
      else
        warn "license not started yet (trial begins on the first license API call)"
        fix "open the app once as admin, or import a .lic file. This is not an outage."
      fi
      if lv_admin_is_stock; then
        fail "admin still has the stock password"
        fix "sudo LVHENG_ADMIN_PASSWORD='…' bash tools/deploy/deploy.sh --yes   (at least 10 characters, a letter and a digit, not admin123). The value is not logged."
      else
        pass "admin password is not the stock hash"
      fi
      demos="$(mysql_root --batch --skip-column-names "$DB_NAME" -e "SELECT COUNT(*) FROM sys_user WHERE del_flag='0' AND status='0' AND user_name IN ('ry','lawyer01','lawyer02','assist01','firmadmin','viewer01')" 2>/dev/null || echo 0)"
      if [[ "${demos:-0}" != "0" ]]; then
        warn "$demos demo accounts are still enabled"
        fix "after the human agrees, disable them: UPDATE sys_user SET status='1' WHERE user_name IN ('ry','lawyer01','lawyer02','assist01','firmadmin','viewer01');"
      else
        pass "demo accounts are disabled or absent"
      fi
    fi
  else
    fail "mysql is up but root login via $ROOT_CNF failed"
    fix "if this host uses a root password, set LVHENG_DB_ROOT_PASSWORD and re-run deploy.sh --yes"
  fi
fi

if lv_port_open "$HTTP_PORT"; then
  pass "published port $HTTP_PORT is open"
else
  fail "nothing is listening on $HTTP_PORT"
  fix "sudo bash tools/deploy/deploy.sh --yes --restart"
fi

if lv_port_open "$BACKEND_PORT"; then
  pass "backend listens on 127.0.0.1:$BACKEND_PORT"
else
  fail "backend is not listening on 127.0.0.1:$BACKEND_PORT"
  fix "sudo bash tools/deploy/deploy.sh --yes --restart"
fi
druid_pw="$(lv_read_key LVHENG_DRUID_PASSWORD)"
druid_body="$(mktemp)"
druid_code="$(curl -s -o "$druid_body" -w '%{http_code}' --max-time 3 "http://127.0.0.1:${BACKEND_PORT}/druid/login.html" || echo 000)"
if [[ "$druid_code" == "200" ]] && grep -qi '<html' "$druid_body" && grep -qi 'druid' "$druid_body"; then
  if [[ -z "$druid_pw" ]]; then
    fail "Druid console is enabled and LVHENG_DRUID_PASSWORD is empty"
    fix "do not open the console with an empty password. Keep statViewServlet.enabled false, or set LVHENG_DRUID_PASSWORD and restart."
  else
    pass "Druid console is enabled and a password is set"
  fi
else
  pass "Druid console is not enabled"
fi
rm -f "$druid_body"

if lv_health_ok; then
  pass "GET /health ok db=up redis=up"
  LV_OUT_HTTP=up; LV_OUT_DB=up; LV_OUT_REDIS=up
  LV_OUT_VERSION="$(HEALTH_BODY="$HEALTH_BODY" python3 -c 'import json,os; j=json.loads(os.environ["HEALTH_BODY"]); d=j.get("data") or j; print(d.get("version",""))')"
  export LV_OUT_HTTP LV_OUT_DB LV_OUT_REDIS LV_OUT_VERSION
  pass "app version ${LV_OUT_VERSION:-unknown}"
else
  fail "GET /health is not healthy (http=${HEALTH_HTTP_CODE:-000})"
  fix "read $STATE_DIR/logs/sys-error.log and $STATE_DIR/logs/backend.console.log (passwords are redacted below if present)"
  lv_tail_backend | while IFS= read -r line; do lv_log "LOG $line"; done || true
  LV_OUT_HTTP=down
  export LV_OUT_HTTP
fi

if lv_web_ok; then
  pass "UI http://127.0.0.1:$HTTP_PORT/ returned the app shell"
  LV_OUT_WEB=up
else
  fail "http://127.0.0.1:$HTTP_PORT/ is not the 律衡 UI"
  fix "sudo bash tools/deploy/deploy.sh --yes --restart"
  LV_OUT_WEB=down
fi
export LV_OUT_WEB

err_files=0
shopt -s nullglob
for f in "$STATE_DIR/logs/sys-error.log" "$STATE_DIR/logs/backend.console.log" "$STATE_DIR/logs/backend.err.log"; do
  if [[ -f "$f" ]]; then
    n="$(tail -n 200 "$f" | grep -c 'ERROR' || true)"
    if [[ "${n:-0}" -gt 0 ]]; then
      warn "$f has $n ERROR lines in the last 200"
      fix "open that file. A refused database login means the password in $SECRETS_FILE does not match MySQL. A Redis connection error means Redis is down."
      tail -n 15 "$f" | lv_redact | while IFS= read -r line; do lv_log "LOG $line"; done || true
    else
      pass "no ERROR in the last 200 lines of $(basename "$f")"
    fi
    err_files=1
  fi
done
shopt -u nullglob
if [[ "$err_files" == "0" ]]; then
  warn "no backend log files yet under $STATE_DIR/logs"
  fix "start the app once: sudo bash tools/deploy/deploy.sh --yes"
fi

ver="$(lv_app_version || true)"
pass "repo version ${ver:-unknown}"
if command -v mysql >/dev/null 2>&1; then
  pass "mysql client $(mysql --version 2>/dev/null | awk '{print $1,$2,$3}')"
fi
if command -v redis-server >/dev/null 2>&1; then
  pass "redis $(redis-server --version 2>/dev/null | awk '{print $1,$2,$3}')"
fi

lv_log "DOCTOR fails=$FAILS warns=$WARNS"
if [[ "$FAILS" -gt 0 ]]; then
  lv_finish 20 "doctor failures=$FAILS warnings=$WARNS"
fi
if [[ "$WARNS" -gt 0 ]]; then
  lv_finish 21 "doctor warnings=$WARNS"
fi
lv_finish 0 "doctor clean"
