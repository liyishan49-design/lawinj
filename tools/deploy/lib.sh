#!/bin/bash
# Shared helpers for the 律衡 Linux deploy toolkit.
# Secrets are read from /etc/lvheng and never printed.

lv_defaults() {
  LV_TOOL="${LV_TOOL:-deploy}"
  DEPLOY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
  REPO="$(cd "$DEPLOY_DIR/../.." && pwd)"
  MANIFEST="$DEPLOY_DIR/sql-manifest.txt"
  STATE_DIR="${LVHENG_STATE_DIR:-/var/lib/lvheng}"
  SECRETS_DIR="${LVHENG_SECRETS_DIR:-/etc/lvheng}"
  # One published port. The UI and /health are both here.
  # The Spring process listens only on 127.0.0.1:$BACKEND_PORT.
  HTTP_PORT="${LVHENG_HTTP_PORT:-8080}"
  BACKEND_PORT="${LVHENG_BACKEND_PORT:-18080}"
  WEB_PORT="$HTTP_PORT"
  RESET_ADMIN=0
  ADMIN_PW="${LVHENG_ADMIN_PASSWORD:-}"
  DB_NAME="${LVHENG_DB_NAME:-lvheng}"
  DB_USER="${LVHENG_DB_USER:-lvheng}"
  HEALTH_TIMEOUT="${LVHENG_HEALTH_TIMEOUT:-180}"
  JAVA_OPTS="${LVHENG_JAVA_OPTS:--Xms512m -Xmx1024m}"
  BIND_ADDR="${LVHENG_BIND:-0.0.0.0}"
  YES="${LVHENG_YES:-0}"
  if [[ "${LVHENG_NONINTERACTIVE:-}" == "1" ]]; then YES=1; fi
  RESTART=0
  BUILD=auto
  SKIP_WEB=0
  APPLY_PENDING=0
  SQL_APPLIED_NEW=0
  SECRETS_FILE=""
  ROOT_CNF=""
  APP_CNF=""
  INSTALL_JSON=""
  JAR_SRC=""
  DIST_SRC=""
}

lv_log() {
  local line
  line="$(date -Is) [$LV_TOOL] $*"
  printf '%s\n' "$line"
  if [[ -n "${STATE_DIR:-}" && -d "$STATE_DIR/logs" ]]; then
    printf '%s\n' "$line" >> "$STATE_DIR/logs/deploy.log" 2>/dev/null || true
  fi
}

lv_redact() {
  sed -E 's/([Pp]assword|[Pp]asswd|[Ss]ecret|[Tt]oken|[Aa]pi[-_]?[Kk]ey)([=:][^ ,;]+)/\1=***/g'
}

lv_finish() {
  local code="$1"
  local detail="${2:-}"
  local result="fail"
  export STATE_DIR HTTP_PORT WEB_PORT DB_NAME SECRETS_FILE LV_TOOL
  export LV_OUT_VERSION LV_OUT_DB LV_OUT_REDIS LV_OUT_HTTP LV_OUT_WEB
  if [[ "$code" == "0" ]]; then result="ok"; fi
  if [[ "$code" == "21" ]]; then result="warn"; fi
  mkdir -p "$STATE_DIR" 2>/dev/null || true
  LV_FINISH_CODE="$code" \
  LV_FINISH_RESULT="$result" \
  LV_FINISH_DETAIL="$detail" \
  LV_FINISH_TOOL="$LV_TOOL" \
  python3 - <<'PY'
import json, os, datetime
obj = {
  "tool": os.environ.get("LV_FINISH_TOOL", ""),
  "result": os.environ.get("LV_FINISH_RESULT", "fail"),
  "ok": os.environ.get("LV_FINISH_CODE") == "0",
  "exit": int(os.environ.get("LV_FINISH_CODE") or "1"),
  "detail": os.environ.get("LV_FINISH_DETAIL", ""),
  "http_port": int(os.environ.get("HTTP_PORT") or "0"),
  "web_port": int(os.environ.get("WEB_PORT") or "0"),
  "db_name": os.environ.get("DB_NAME", ""),
  "state_dir": os.environ.get("STATE_DIR", ""),
  "secrets_file": os.environ.get("SECRETS_FILE", ""),
  "version": os.environ.get("LV_OUT_VERSION", ""),
  "db": os.environ.get("LV_OUT_DB", ""),
  "redis": os.environ.get("LV_OUT_REDIS", ""),
  "http": os.environ.get("LV_OUT_HTTP", ""),
  "web": os.environ.get("LV_OUT_WEB", ""),
  "time": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
}
extra = os.environ.get("LV_STATUS_EXTRA", "")
if extra and os.path.isfile(extra):
    try:
        obj.update(json.load(open(extra, encoding="utf-8")))
    except Exception:
        pass
text = json.dumps(obj, ensure_ascii=False, separators=(",", ":"))
path = os.path.join(os.environ.get("STATE_DIR", "/tmp"), "status.json")
try:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text + "\n")
    os.chmod(path, 0o644)
except Exception:
    pass
print("LVHENG_STATUS=" + text)
PY
  exit "$code"
}

lv_die() {
  local code="$1"
  shift
  lv_log "ERROR $*"
  lv_finish "$code" "$*"
}

lv_escalate() {
  if [[ "$(id -u)" -eq 0 ]]; then
    return 0
  fi
  export LVHENG_NODE="${LVHENG_NODE:-$(command -v node || true)}"
  export LVHENG_NPM="${LVHENG_NPM:-$(command -v npm || true)}"
  export LVHENG_MVN="${LVHENG_MVN:-$(command -v mvn || true)}"
  if sudo -n true 2>/dev/null; then
    exec sudo -E bash "$0" "$@"
  fi
  echo "need root: sudo bash $0 --yes" >&2
  exit 2
}

lv_require_yes() {
  if [[ "$YES" == "1" ]]; then
    return 0
  fi
  if [[ -t 0 ]]; then
    lv_die 1 "refusing to change this machine without --yes (or LVHENG_YES=1)"
  fi
  YES=1
  lv_log "stdin is not a terminal; continuing non-interactively"
}

lv_lock() {
  mkdir -p "$STATE_DIR/run"
  exec 9>"$STATE_DIR/run/deploy.lock"
  flock -n 9 || lv_die 2 "another deploy or upgrade holds $STATE_DIR/run/deploy.lock"
}

lv_prepare_dirs() {
  mkdir -p "$STATE_DIR/logs" "$STATE_DIR/run" "$STATE_DIR/backups" \
    "$STATE_DIR/releases" "$STATE_DIR/app" "$STATE_DIR/upload" "$SECRETS_DIR"
  chmod 700 "$STATE_DIR" "$SECRETS_DIR" || true
  chmod 700 "$STATE_DIR/run" "$STATE_DIR/backups" || true
  touch "$STATE_DIR/logs/deploy.log"
  chmod 640 "$STATE_DIR/logs/deploy.log" || true
  SECRETS_FILE="$SECRETS_DIR/secrets.env"
  ROOT_CNF="$SECRETS_DIR/mysql-root.cnf"
  APP_CNF="$SECRETS_DIR/mysql-app.cnf"
  INSTALL_JSON="$STATE_DIR/install.json"
  WEB_PORT="$HTTP_PORT"
  export SECRETS_FILE STATE_DIR HTTP_PORT WEB_PORT BACKEND_PORT DB_NAME DB_USER REPO
}

lv_discover_tools() {
  local d n
  if [[ -n "${LVHENG_NPM:-}" && -x "$LVHENG_NPM" ]]; then
    export PATH="$(dirname "$LVHENG_NPM"):$PATH"
  fi
  if [[ -n "${LVHENG_MVN:-}" && -x "$LVHENG_MVN" ]]; then
    export PATH="$(dirname "$LVHENG_MVN"):$PATH"
  fi
  if [[ -n "${LVHENG_NODE:-}" && -x "$LVHENG_NODE" ]]; then
    export PATH="$(dirname "$LVHENG_NODE"):$PATH"
  fi
  if ! command -v node >/dev/null 2>&1; then
    for n in /exec-daemon/node /usr/local/bin/node /usr/bin/node; do
      if [[ -x "$n" ]]; then
        export PATH="$(dirname "$n"):$PATH"
        break
      fi
    done
  fi
  if ! command -v npm >/dev/null 2>&1; then
    for d in /home/*/.nvm/versions/node/*/bin /root/.nvm/versions/node/*/bin; do
      if [[ -x "$d/npm" ]]; then
        export PATH="$d:$PATH"
        break
      fi
    done
  fi
}

lv_systemd_ok() {
  command -v systemctl >/dev/null 2>&1 || return 1
  systemctl show-environment >/dev/null 2>&1
}

lv_port_open() {
  python3 - "$1" <<'PY'
import socket, sys
p = int(sys.argv[1])
s = socket.socket()
s.settimeout(0.5)
try:
    s.connect(("127.0.0.1", p))
except Exception:
    sys.exit(1)
finally:
    s.close()
sys.exit(0)
PY
}

lv_java_major() {
  local line major
  line="$(java -version 2>&1 | head -n 1 || true)"
  major="$(printf '%s\n' "$line" | sed -n 's/.* version "\([0-9][0-9]*\).*/\1/p' | head -n 1)"
  if [[ -z "$major" || "$major" == "1" ]]; then
    major="$(printf '%s\n' "$line" | sed -n 's/.* version "1\.\([0-9][0-9]*\).*/\1/p' | head -n 1)"
  fi
  printf '%s' "$major"
}

lv_app_version() {
  sed -n 's:.*<ruoyi.version>\([^<]*\)</ruoyi.version>.*:\1:p' "$REPO/ruoyi/pom.xml" | head -n 1
}

lv_mem_mb() {
  awk '/MemTotal:/ { printf "%d", $2/1024 }' /proc/meminfo
}

lv_disk_free_mb() {
  local path="$1"
  mkdir -p "$path" 2>/dev/null || true
  df -Pm "$path" | awk 'NR==2 { print $4 }'
}

lv_rand_hex() {
  python3 -c 'import secrets,sys; print(secrets.token_hex(int(sys.argv[1])))' "$1"
}

lv_read_key() {
  local key="$1" line
  [[ -f "$SECRETS_FILE" ]] || return 0
  line="$(grep -E "^${key}=" "$SECRETS_FILE" | tail -n 1 || true)"
  printf '%s' "${line#*=}"
}

lv_upsert_key() {
  local key="$1" value="$2" tmp
  touch "$SECRETS_FILE"
  chmod 600 "$SECRETS_FILE"
  tmp="$(mktemp)"
  if [[ -s "$SECRETS_FILE" ]]; then
    grep -v -E "^${key}=" "$SECRETS_FILE" > "$tmp" || true
  fi
  printf '%s=%s\n' "$key" "$value" >> "$tmp"
  mv "$tmp" "$SECRETS_FILE"
  chmod 600 "$SECRETS_FILE"
}

lv_ensure_secrets() {
  umask 077
  if [[ ! -f "$SECRETS_FILE" ]]; then
    printf '%s\n' '# Generated by tools/deploy. Do not commit.' > "$SECRETS_FILE"
    chmod 600 "$SECRETS_FILE"
  fi
  local k bytes
  # name bytes
  for pair in "LVHENG_DB_PASSWORD 24" "LVHENG_TOKEN_SECRET 32" "LVHENG_DRUID_PASSWORD 24" "LVHENG_LICENSE_SECRET 32"; do
    set -- $pair
    k="$1"
    bytes="$2"
    if [[ -z "$(lv_read_key "$k")" ]]; then
      lv_upsert_key "$k" "$(lv_rand_hex "$bytes")"
      lv_log "SECRET generated $k -> $SECRETS_FILE"
    else
      lv_log "SECRET kept $k"
    fi
  done
  if [[ -n "${HUOSHAN_API_KEY:-}" && -z "$(lv_read_key HUOSHAN_API_KEY)" ]]; then
    lv_upsert_key HUOSHAN_API_KEY "$HUOSHAN_API_KEY"
    lv_log "SECRET kept HUOSHAN_API_KEY from the environment (value not logged)"
  fi
  local app_pw root_pw root_auth
  app_pw="$(lv_read_key LVHENG_DB_PASSWORD)"
  root_pw="${LVHENG_DB_ROOT_PASSWORD:-}"
  if lv_mysql_socket_ok; then
    root_auth="socket"
  else
    root_auth="password"
  fi
  cat > "$SECRETS_DIR/db.ini" <<EOF
# Generated by tools/deploy. Do not commit.
root_auth=$root_auth
root_password=$root_pw
app_user=$DB_USER
app_password=$app_pw
db_name=$DB_NAME
EOF
  chmod 600 "$SECRETS_DIR/db.ini"
  lv_write_mysql_cnf
}

lv_mysql_socket_ok() {
  mysql --connect-timeout=10 --protocol=socket -u root -e "SELECT 1" >/dev/null 2>&1
}

lv_write_mysql_cnf() {
  local sock app_pw
  sock=""
  for s in /var/run/mysqld/mysqld.sock /tmp/mysql.sock /var/lib/mysql/mysql.sock; do
    if [[ -S "$s" ]]; then sock="$s"; break; fi
  done
  umask 077
  {
    printf '%s\n' '[client]' 'user=root'
    if [[ -n "$sock" ]] && lv_mysql_socket_ok; then
      printf '%s\n' 'protocol=socket' "socket=$sock"
    elif [[ -n "${LVHENG_DB_ROOT_PASSWORD:-}" ]]; then
      printf '%s\n' 'protocol=tcp' 'host=127.0.0.1' "password=${LVHENG_DB_ROOT_PASSWORD}"
    else
      printf '%s\n' 'protocol=socket'
      [[ -n "$sock" ]] && printf '%s\n' "socket=$sock"
    fi
  } > "$ROOT_CNF"
  chmod 600 "$ROOT_CNF"
  app_pw="$(lv_read_key LVHENG_DB_PASSWORD)"
  cat > "$APP_CNF" <<EOF
[client]
user=$DB_USER
password=$app_pw
protocol=tcp
host=127.0.0.1
EOF
  chmod 600 "$APP_CNF"
}

mysql_root() {
  mysql --defaults-extra-file="$ROOT_CNF" --connect-timeout=10 "$@"
}

lv_mysql_alive() {
  mysqladmin --connect-timeout=10 --protocol=socket ping >/dev/null 2>&1 || mysqladmin --connect-timeout=10 --protocol=tcp -h127.0.0.1 ping >/dev/null 2>&1
}

lv_redis_alive() {
  redis-cli -h 127.0.0.1 ping 2>/dev/null | grep -q PONG
}

lv_install_packages() {
  local need_mysql=0 need_redis=0
  if ! command -v mysql >/dev/null 2>&1 && ! command -v mysqld >/dev/null 2>&1; then
    need_mysql=1
  fi
  if ! command -v redis-server >/dev/null 2>&1 && ! command -v redis-cli >/dev/null 2>&1; then
    need_redis=1
  fi
  if [[ "$need_mysql" == "0" && "$need_redis" == "0" ]]; then
    return 0
  fi
  lv_log "INSTALL mysql/redis packages (mysql=$need_mysql redis=$need_redis)"
  if command -v apt-get >/dev/null 2>&1; then
    DEBIAN_FRONTEND=noninteractive apt-get update -qq
    DEBIAN_FRONTEND=noninteractive apt-get install -y mysql-server redis-server
  elif command -v dnf >/dev/null 2>&1; then
    dnf install -y mysql-server redis
  elif command -v yum >/dev/null 2>&1; then
    yum install -y mysql-server redis
  else
    lv_die 3 "MySQL or Redis is missing and no supported package manager was found. Install MySQL 8 and Redis, then re-run."
  fi
}

lv_start_mysql() {
  local i
  if lv_mysql_alive; then
    lv_log "CHECK ok mysql already listening"
    return 0
  fi
  lv_log "START mysql"
  if lv_systemd_ok; then
    systemctl enable mysql >/dev/null 2>&1 || systemctl enable mysqld >/dev/null 2>&1 || true
    systemctl start mysql >/dev/null 2>&1 || systemctl start mysqld >/dev/null 2>&1 || true
  fi
  if ! lv_mysql_alive && command -v service >/dev/null 2>&1; then
    service mysql start >/dev/null 2>&1 || service mysqld start >/dev/null 2>&1 || true
  fi
  if ! lv_mysql_alive && command -v mysqld_safe >/dev/null 2>&1; then
    mysqld_safe --user=mysql >/var/log/mysql-safe.log 2>&1 &
  fi
  for i in $(seq 1 60); do
    if lv_mysql_alive; then
      lv_log "CHECK ok mysql"
      return 0
    fi
    sleep 1
  done
  lv_die 3 "MySQL did not start. Read /var/log/mysql/error.log and re-run. Fix: service mysql start"
}

lv_start_redis() {
  local i
  if lv_redis_alive; then
    lv_log "CHECK ok redis already listening"
    return 0
  fi
  lv_log "START redis"
  if lv_systemd_ok; then
    systemctl enable redis-server >/dev/null 2>&1 || systemctl enable redis >/dev/null 2>&1 || true
    systemctl start redis-server >/dev/null 2>&1 || systemctl start redis >/dev/null 2>&1 || true
  fi
  if ! lv_redis_alive && command -v service >/dev/null 2>&1; then
    service redis-server start >/dev/null 2>&1 || service redis start >/dev/null 2>&1 || true
  fi
  if ! lv_redis_alive && command -v redis-server >/dev/null 2>&1; then
    redis-server --daemonize yes --bind 127.0.0.1 --port 6379 --protected-mode yes \
      --dir "$STATE_DIR" --dbfilename lvheng-dump.rdb >/dev/null 2>&1 || true
  fi
  for i in $(seq 1 30); do
    if lv_redis_alive; then
      lv_log "CHECK ok redis"
      return 0
    fi
    sleep 1
  done
  lv_die 3 "Redis did not start. Fix: redis-server --bind 127.0.0.1 --port 6379 --daemonize yes"
}

lv_check_env() {
  local major mem disk
  if ! command -v python3 >/dev/null 2>&1; then
    lv_die 2 "python3 is required by the deploy scripts. Fix: install python3 and re-run."
  fi
  if ! command -v curl >/dev/null 2>&1; then
    lv_die 2 "curl is required. Fix: install curl and re-run."
  fi
  if ! command -v java >/dev/null 2>&1; then
    lv_die 2 "Java is not installed. Fix: install OpenJDK 17 or newer and re-run."
  fi
  major="$(lv_java_major)"
  if [[ -z "$major" || "$major" -lt 17 ]]; then
    lv_die 2 "Java $major is too old. Fix: install OpenJDK 17+ (the backend pom targets 17)."
  fi
  lv_log "CHECK ok java $major"
  mem="$(lv_mem_mb)"
  if [[ -n "$mem" && "$mem" -lt 1024 ]]; then
    lv_die 2 "Only ${mem}MB RAM. Fix: give the machine at least 2GB before installing 律衡."
  fi
  if [[ -n "$mem" && "$mem" -lt 2048 ]]; then
    lv_log "WARN memory ${mem}MB is below 2048MB. The app can start but will be tight."
  else
    lv_log "CHECK ok memory ${mem}MB"
  fi
  disk="$(lv_disk_free_mb "$STATE_DIR")"
  if [[ -n "$disk" && "$disk" -lt 2048 ]]; then
    lv_die 2 "Only ${disk}MB free on $STATE_DIR. Fix: free at least 2GB and re-run."
  fi
  lv_log "CHECK ok disk ${disk}MB free"
  if [[ ! -f "$MANIFEST" ]]; then
    lv_die 2 "Missing SQL manifest $MANIFEST"
  fi
}

lv_ensure_database() {
  local pw esc
  pw="$(lv_read_key LVHENG_DB_PASSWORD)"
  if [[ -z "$pw" ]]; then
    lv_die 4 "LVHENG_DB_PASSWORD is empty in $SECRETS_FILE"
  fi
  esc="${pw//\'/\'\'}"
  mysql_root --batch -e "CREATE DATABASE IF NOT EXISTS \`$DB_NAME\` CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;" \
    || lv_die 4 "Cannot create database $DB_NAME. Fix: confirm root can log in (socket or LVHENG_DB_ROOT_PASSWORD)."
  mysql_root --batch -e "CREATE USER IF NOT EXISTS '${DB_USER}'@'localhost' IDENTIFIED BY '${esc}';" || lv_die 4 "CREATE USER localhost failed"
  mysql_root --batch -e "CREATE USER IF NOT EXISTS '${DB_USER}'@'127.0.0.1' IDENTIFIED BY '${esc}';" || lv_die 4 "CREATE USER 127.0.0.1 failed"
  mysql_root --batch -e "ALTER USER '${DB_USER}'@'localhost' IDENTIFIED BY '${esc}'; ALTER USER '${DB_USER}'@'127.0.0.1' IDENTIFIED BY '${esc}'; GRANT ALL PRIVILEGES ON \`$DB_NAME\`.* TO '${DB_USER}'@'localhost'; GRANT ALL PRIVILEGES ON \`$DB_NAME\`.* TO '${DB_USER}'@'127.0.0.1'; FLUSH PRIVILEGES;" \
    || lv_die 4 "GRANT for $DB_USER failed"
  mysql_root --batch -e "SET GLOBAL max_allowed_packet=67108864;" >/dev/null 2>&1 || true
  mysql --defaults-extra-file="$APP_CNF" --connect-timeout=10 --batch -e "SELECT 1" >/dev/null 2>&1 \
    || lv_die 4 "App user $DB_USER cannot log in via TCP. Fix: re-run deploy.sh --yes"
  lv_log "CHECK ok database $DB_NAME user $DB_USER"
}

lv_record_sql() {
  local rel="$1" sum="$2" kind="$3"
  mysql_root --batch "$DB_NAME" -e "INSERT INTO lv_schema_migration (filename, checksum, kind, applied_at) VALUES ('${rel}', '${sum}', '${kind}', NOW());" \
    || { lv_log "ERROR could not record migration $rel"; return 4; }
}

lv_apply_sql() {
  local kind rel path sum existing sys_user mig_count baseline
  mysql_root --batch "$DB_NAME" -e "CREATE TABLE IF NOT EXISTS lv_schema_migration (
    filename varchar(255) NOT NULL,
    checksum char(64) NOT NULL,
    kind varchar(16) NOT NULL,
    applied_at datetime NOT NULL,
    PRIMARY KEY (filename)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;" || { lv_log "ERROR cannot create lv_schema_migration"; return 4; }
  sys_user="$(mysql_root --batch --skip-column-names -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${DB_NAME}' AND table_name='sys_user'")"
  mig_count="$(mysql_root --batch --skip-column-names -e "SELECT COUNT(*) FROM \`${DB_NAME}\`.lv_schema_migration")"
  baseline=0
  if [[ "$sys_user" != "0" && "$mig_count" == "0" ]]; then
    baseline=1
    lv_log "BASELINE existing database (sys_user present, no migration rows)"
    if [[ "$APPLY_PENDING" == "1" ]]; then
      lv_log "BASELINE bootstrap files marked applied; migrate files will execute"
    else
      lv_log "BASELINE every current manifest file will be marked applied and not executed"
      lv_log "BASELINE to execute unrecorded migrate files: deploy.sh --yes --apply-pending"
    fi
  fi
  SQL_APPLIED_NEW=0
  local line
  mapfile -t _lv_manifest < "$MANIFEST"
  for line in "${_lv_manifest[@]}"; do
    read -r kind rel <<<"$line"
    [[ -z "${kind:-}" ]] && continue
    [[ "$kind" == \#* ]] && continue
    path="$REPO/$rel"
    if [[ ! -f "$path" ]]; then
      lv_log "ERROR SQL file missing: $rel"
      return 4
    fi
    sum="$(sha256sum "$path" | awk '{print $1}')"
    existing="$(mysql_root --batch --skip-column-names "$DB_NAME" -e "SELECT checksum FROM lv_schema_migration WHERE filename='${rel}'" || true)"
    if [[ -n "$existing" ]]; then
      if [[ "$existing" != "$sum" ]]; then
        lv_log "WARN checksum changed for $rel; left as already applied. Add a new SQL file instead of editing this one."
      else
        lv_log "SKIP $rel"
      fi
      continue
    fi
    if [[ "$baseline" == "1" ]]; then
      if [[ "$kind" == "migrate" && "$APPLY_PENDING" == "1" ]]; then
        lv_log "APPLY $rel"
        mysql_root --default-character-set=utf8mb4 --max-allowed-packet=67108864 "$DB_NAME" < "$path" \
          || { lv_log "ERROR SQL failed: $rel. This file was not recorded. Fix the error and re-run."; return 4; }
        lv_record_sql "$rel" "$sum" "$kind" || return 4
        SQL_APPLIED_NEW=1
      else
        lv_record_sql "$rel" "$sum" "$kind"
        lv_log "BASELINE $rel"
      fi
      continue
    fi
    lv_log "APPLY $rel"
    mysql_root --default-character-set=utf8mb4 --max-allowed-packet=67108864 "$DB_NAME" < "$path" \
      || { lv_log "ERROR SQL failed: $rel. This file was not recorded. Fix the error and re-run."; return 4; }
    lv_record_sql "$rel" "$sum" "$kind" || return 4
    SQL_APPLIED_NEW=1
  done
  if [[ -n "${EXTRA_SQL:-}" ]]; then
    local base relx sumx
    for path in $EXTRA_SQL; do
      [[ -f "$path" ]] || { lv_log "ERROR extra SQL not found: $path"; return 4; }
      base="$(basename "$path")"
      relx="extra/$base"
      sumx="$(sha256sum "$path" | awk '{print $1}')"
      existing="$(mysql_root --batch --skip-column-names "$DB_NAME" -e "SELECT checksum FROM lv_schema_migration WHERE filename='${relx}'" || true)"
      if [[ "$existing" == "$sumx" ]]; then
        lv_log "SKIP $relx"
        continue
      fi
      if [[ -n "$existing" ]]; then
        lv_log "ERROR extra SQL $relx changed checksum after it was applied. Rename the file."
        return 4
      fi
      lv_log "APPLY $relx"
      mysql_root --default-character-set=utf8mb4 --max-allowed-packet=67108864 "$DB_NAME" < "$path" \
        || { lv_log "ERROR SQL failed: $relx"; return 4; }
      lv_record_sql "$relx" "$sumx" "migrate" || return 4
      SQL_APPLIED_NEW=1
    done
  fi
}

lv_need_backend_build() {
  local jar="$REPO/ruoyi/ruoyi-admin/target/ruoyi-admin.jar"
  if [[ "$BUILD" == "1" ]]; then return 0; fi
  if [[ "$BUILD" == "0" ]]; then return 1; fi
  [[ ! -f "$jar" ]]
}

lv_need_frontend_build() {
  if [[ "$SKIP_WEB" == "1" ]]; then return 1; fi
  if [[ "$BUILD" == "1" ]]; then return 0; fi
  if [[ "$BUILD" == "0" ]]; then return 1; fi
  [[ ! -f "$REPO/ruoyi-ui/dist/index.html" ]]
}

lv_build() {
  local jar="$REPO/ruoyi/ruoyi-admin/target/ruoyi-admin.jar"
  if lv_need_backend_build; then
    if ! command -v mvn >/dev/null 2>&1; then
      lv_die 5 "Maven is missing and the jar is not built. Fix: install Maven, or copy ruoyi-admin.jar into ruoyi/ruoyi-admin/target/ and re-run with --skip-build."
    fi
    lv_log "BUILD backend (mvn -DskipTests package)"
    (
      cd "$REPO/ruoyi"
      mvn -DskipTests package
    ) || lv_die 5 "Backend build failed. Read the Maven log above and re-run."
  else
    lv_log "SKIP backend build (jar present or --skip-build)"
  fi
  if [[ ! -f "$jar" ]]; then
    lv_die 5 "Backend jar missing: $jar"
  fi
  JAR_SRC="$jar"
  if lv_need_frontend_build; then
    if ! command -v npm >/dev/null 2>&1; then
      lv_die 5 "npm is missing and ruoyi-ui/dist is not built. Fix: install Node.js 18+ or run with --skip-build after building dist."
    fi
    lv_log "BUILD frontend (npm install && npm run build:prod)"
    (
      cd "$REPO/ruoyi-ui"
      export NODE_OPTIONS="${NODE_OPTIONS:---openssl-legacy-provider}"
      if [[ ! -d node_modules ]]; then
        npm install --no-audit --no-fund
      fi
      npm run build:prod
    ) || lv_die 5 "Frontend build failed. Fix: Node 18+ and NODE_OPTIONS=--openssl-legacy-provider, then re-run."
  else
    lv_log "SKIP frontend build"
  fi
  if [[ "$SKIP_WEB" != "1" && ! -f "$REPO/ruoyi-ui/dist/index.html" ]]; then
    lv_die 5 "Frontend dist missing: ruoyi-ui/dist/index.html"
  fi
  DIST_SRC="$REPO/ruoyi-ui/dist"
}

lv_sync_runtime() {
  local jar_dest="$STATE_DIR/app/ruoyi-admin.jar"
  cp -a "$JAR_SRC" "$jar_dest"
  if [[ "$SKIP_WEB" != "1" ]]; then
    rm -rf "$STATE_DIR/app/dist"
    cp -a "$DIST_SRC" "$STATE_DIR/app/dist"
  fi
  lv_log "SYNC runtime -> $STATE_DIR/app"
}

lv_runtime_sha() {
  sha256sum "$STATE_DIR/app/ruoyi-admin.jar" 2>/dev/null | awk '{print $1}'
}

lv_write_launchers() {
  local java_bin
  java_bin="$(command -v java)"
  cat > "$STATE_DIR/run/backend.sh" <<EOF
#!/bin/bash
set -a
. "$SECRETS_FILE"
set +a
export LOG_PATH="$STATE_DIR/logs"
cd "$REPO/ruoyi/ruoyi-admin"
exec "$java_bin" $JAVA_OPTS -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai \\
  -jar "$STATE_DIR/app/ruoyi-admin.jar" \\
  --server.port=$BACKEND_PORT \\
  --server.address=127.0.0.1 \\
  --ruoyi.profile="$STATE_DIR/upload" \\
  --spring.devtools.restart.enabled=false
EOF
  chmod 700 "$STATE_DIR/run/backend.sh"
  cat > "$STATE_DIR/run/web.sh" <<EOF
#!/bin/bash
export LVHENG_DIST="$STATE_DIR/app/dist"
exec "$(command -v python3)" "$REPO/tools/serve-dist.py" --port $HTTP_PORT --backend "http://127.0.0.1:$BACKEND_PORT"
EOF
  chmod 700 "$STATE_DIR/run/web.sh"
}

lv_write_units() {
  lv_systemd_ok || return 0
  cat > /etc/systemd/system/lvheng-app.service <<EOF
[Unit]
Description=律衡 LawDesk backend
After=network.target
Wants=network.target

[Service]
Type=simple
EnvironmentFile=$SECRETS_FILE
Environment=LOG_PATH=$STATE_DIR/logs
WorkingDirectory=$REPO/ruoyi/ruoyi-admin
ExecStart=$STATE_DIR/run/backend.sh
Restart=on-failure
RestartSec=5
SuccessExitStatus=
LimitNOFILE=65535

[Install]
WantedBy=multi-user.target
EOF
  # backend.sh already sources secrets; EnvironmentFile is a second copy for the unit.
  # ExecStart cannot be a shell script that sources AND also be Type=simple with a script
  # that execs java. That is fine: the script execs java, so the main PID is java.
  cat > /etc/systemd/system/lvheng-web.service <<EOF
[Unit]
Description=律衡 LawDesk frontend
After=lvheng-app.service
Wants=lvheng-app.service

[Service]
Type=simple
Environment=LVHENG_DIST=$STATE_DIR/app/dist
ExecStart=$STATE_DIR/run/web.sh
Restart=on-failure
RestartSec=3

[Install]
WantedBy=multi-user.target
EOF
  systemctl daemon-reload
  systemctl enable lvheng-app.service lvheng-web.service >/dev/null 2>&1 || true
}

lv_pid_alive() {
  local pidfile="$1" pid
  [[ -f "$pidfile" ]] || return 1
  pid="$(cat "$pidfile" 2>/dev/null || true)"
  [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null
}

lv_stop_pid() {
  local pidfile="$1" pid i
  [[ -f "$pidfile" ]] || return 0
  pid="$(cat "$pidfile" 2>/dev/null || true)"
  if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
    kill "$pid" 2>/dev/null || true
    for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
      kill -0 "$pid" 2>/dev/null || break
      sleep 1
    done
    if kill -0 "$pid" 2>/dev/null; then
      kill -9 "$pid" 2>/dev/null || true
    fi
  fi
  rm -f "$pidfile"
}

lv_stop_app() {
  if lv_systemd_ok; then
    systemctl stop lvheng-web.service >/dev/null 2>&1 || true
    systemctl stop lvheng-app.service >/dev/null 2>&1 || true
  fi
  lv_stop_pid "$STATE_DIR/run/web.pid"
  lv_stop_pid "$STATE_DIR/run/backend.pid"
  local i
  for i in $(seq 1 20); do
    if ! lv_port_open "$BACKEND_PORT" && { [[ "$SKIP_WEB" == "1" ]] || ! lv_port_open "$HTTP_PORT"; }; then
      return 0
    fi
    sleep 1
  done
}

lv_start_app() {
  lv_write_launchers
  mkdir -p "$STATE_DIR/logs" "$STATE_DIR/upload"
  if lv_systemd_ok; then
    lv_write_units
    systemctl restart lvheng-app.service
    if [[ "$SKIP_WEB" != "1" ]]; then
      systemctl restart lvheng-web.service || true
    fi
    lv_log "START systemd lvheng-app"
    return 0
  fi
  lv_log "START pid supervisor (systemd is not available on this host)"
  if lv_port_open "$BACKEND_PORT"; then
    lv_log "ERROR port $BACKEND_PORT is already in use. Fix: stop the old backend or set LVHENG_BACKEND_PORT."
    return 2
  fi
  if [[ "$SKIP_WEB" != "1" ]] && lv_port_open "$HTTP_PORT"; then
    lv_log "ERROR port $HTTP_PORT is already in use. Fix: stop the other process or re-run with --http-port."
    return 2
  fi
  # 9>&- so the app does not inherit the deploy lock.
  nohup "$STATE_DIR/run/backend.sh" >> "$STATE_DIR/logs/backend.console.log" 2>&1 9>&- &
  echo $! > "$STATE_DIR/run/backend.pid"
  local i
  for i in $(seq 1 90); do
    if lv_port_open "$BACKEND_PORT"; then
      break
    fi
    if ! lv_pid_alive "$STATE_DIR/run/backend.pid"; then
      lv_log "ERROR backend exited before it listened on 127.0.0.1:$BACKEND_PORT"
      return 6
    fi
    sleep 1
  done
  if [[ "$SKIP_WEB" != "1" ]]; then
    nohup "$STATE_DIR/run/web.sh" >> "$STATE_DIR/logs/web.console.log" 2>&1 9>&- &
    echo $! > "$STATE_DIR/run/web.pid"
  fi
}

lv_backend_alive() {
  if lv_systemd_ok; then
    systemctl is-active --quiet lvheng-app.service && return 0
  fi
  lv_pid_alive "$STATE_DIR/run/backend.pid"
}

lv_health_body() {
  local tmp code
  tmp="$(mktemp)"
  code="$(curl -s -o "$tmp" -w '%{http_code}' --max-time 5 "http://127.0.0.1:${HTTP_PORT}/health" || echo 000)"
  HEALTH_HTTP_CODE="$code"
  HEALTH_BODY="$(cat "$tmp" 2>/dev/null || true)"
  rm -f "$tmp"
}

lv_health_ok() {
  lv_health_body
  HEALTH_BODY="$HEALTH_BODY" python3 - <<'PY'
import json, os, sys
raw = os.environ.get("HEALTH_BODY", "")
try:
    j = json.loads(raw)
except Exception:
    sys.exit(1)
data = j.get("data") if isinstance(j.get("data"), dict) else j
if data.get("ok") is True and str(data.get("db", "")).startswith("up") and str(data.get("redis", "")).startswith("up"):
    sys.exit(0)
sys.exit(1)
PY
}

lv_wait_health() {
  local i
  for i in $(seq 1 "$HEALTH_TIMEOUT"); do
    if lv_health_ok; then
      LV_OUT_HTTP="up"
      LV_OUT_DB="up"
      LV_OUT_REDIS="up"
      LV_OUT_VERSION="$(HEALTH_BODY="$HEALTH_BODY" python3 - <<'PY'
import json, os
j = json.loads(os.environ["HEALTH_BODY"])
data = j.get("data") if isinstance(j.get("data"), dict) else j
print(data.get("version", ""))
PY
)"
      export LV_OUT_HTTP LV_OUT_DB LV_OUT_REDIS LV_OUT_VERSION
      lv_log "HEALTH ok http=$HEALTH_HTTP_CODE db=up redis=up version=$LV_OUT_VERSION"
      return 0
    fi
    if ! lv_backend_alive && [[ "$i" -gt 25 ]]; then
      lv_log "ERROR backend process is not running"
      lv_tail_backend
      return 1
    fi
    sleep 1
  done
  lv_log "ERROR health check timed out after ${HEALTH_TIMEOUT}s (last http=$HEALTH_HTTP_CODE)"
  lv_tail_backend
  return 1
}

lv_tail_backend() {
  local f
  for f in "$STATE_DIR/logs/backend.console.log" "$STATE_DIR/logs/sys-error.log" "$STATE_DIR/logs/backend.err.log"; do
    if [[ -f "$f" ]]; then
      lv_log "TAIL $f"
      tail -n 40 "$f" | lv_redact || true
    fi
  done
}

lv_web_ok() {
  local tmp code
  tmp="$(mktemp)"
  code="$(curl -s -o "$tmp" -w '%{http_code}' --max-time 5 "http://127.0.0.1:${HTTP_PORT}/" || echo 000)"
  if [[ "$code" == "200" ]] && grep -Eq 'id=("app"|app[> ])' "$tmp"; then
    rm -f "$tmp"
    return 0
  fi
  rm -f "$tmp"
  return 1
}

lv_write_install_json() {
  local supervisor="pid" ver sha
  if lv_systemd_ok; then supervisor="systemd"; fi
  ver="$(lv_app_version)"
  sha="$(lv_runtime_sha)"
  INSTALL_SUPERVISOR="$supervisor" INSTALL_VERSION="$ver" INSTALL_SHA="$sha" \
  python3 - <<'PY'
import json, os
obj = {
  "repo": os.environ["REPO"],
  "state_dir": os.environ["STATE_DIR"],
  "secrets_file": os.environ["SECRETS_FILE"],
  "jar": os.path.join(os.environ["STATE_DIR"], "app", "ruoyi-admin.jar"),
  "dist": os.path.join(os.environ["STATE_DIR"], "app", "dist"),
  "http_port": int(os.environ["HTTP_PORT"]),
  "web_port": int(os.environ["HTTP_PORT"]),
  "backend_port": int(os.environ.get("BACKEND_PORT") or "18080"),
  "backend_bind": "127.0.0.1",
  "db_name": os.environ["DB_NAME"],
  "db_user": os.environ["DB_USER"],
  "supervisor": os.environ["INSTALL_SUPERVISOR"],
  "version": os.environ.get("INSTALL_VERSION", ""),
  "jar_sha256": os.environ.get("INSTALL_SHA", ""),
}
path = os.path.join(os.environ["STATE_DIR"], "install.json")
with open(path, "w", encoding="utf-8") as f:
    json.dump(obj, f, indent=2)
    f.write("\n")
os.chmod(path, 0o644)
PY
}

lv_load_install() {
  [[ -f "$INSTALL_JSON" ]] || return 1
  eval "$(python3 - <<PY
import json
j=json.load(open("$INSTALL_JSON", encoding="utf-8"))
def q(v):
    return "'" + str(v).replace("'", "'\\''") + "'"
print("HTTP_PORT=" + q(j.get("http_port", 8080)))
print("WEB_PORT=" + q(j.get("http_port", 8080)))
print("BACKEND_PORT=" + q(j.get("backend_port", 18080)))
print("DB_NAME=" + q(j.get("db_name", "lvheng")))
print("DB_USER=" + q(j.get("db_user", "lvheng")))
print("export HTTP_PORT WEB_PORT BACKEND_PORT DB_NAME DB_USER")
PY
)"
}

lv_backup_db() {
  local dest="$1"
  mkdir -p "$(dirname "$dest")"
  lv_log "BACKUP database -> $dest"
  mysqldump --defaults-extra-file="$ROOT_CNF" --single-transaction --quick --routines --events \
    --no-tablespaces --default-character-set=utf8mb4 --add-drop-database --databases "$DB_NAME" > "$dest"
  local sz
  sz="$(wc -c < "$dest" | tr -d ' ')"
  if [[ "$sz" -lt 200000 ]]; then
    lv_log "ERROR backup is only ${sz} bytes"
    return 1
  fi
  chmod 600 "$dest" || true
  lv_log "BACKUP ok bytes=$sz"
  return 0
}

lv_snapshot_runtime() {
  local dest="$1"
  mkdir -p "$dest"
  cp -a "$STATE_DIR/app/ruoyi-admin.jar" "$dest/ruoyi-admin.jar"
  if [[ -d "$STATE_DIR/app/dist" ]]; then
    tar -C "$STATE_DIR/app" -czf "$dest/dist.tgz" dist
  fi
  lv_log "SNAPSHOT runtime -> $dest"
}

lv_write_rollback_manifest() {
  local dir="$1" sql="$2"
  RB_DIR="$dir" RB_SQL="$sql" python3 - <<'PY'
import json, os, datetime
obj = {
  "created": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
  "db_backup": os.environ["RB_SQL"],
  "release_dir": os.environ["RB_DIR"],
  "jar": os.path.join(os.environ["RB_DIR"], "ruoyi-admin.jar"),
  "dist": os.path.join(os.environ["RB_DIR"], "dist.tgz"),
  "http_port": int(os.environ.get("HTTP_PORT") or "8080"),
  "web_port": int(os.environ.get("WEB_PORT") or os.environ.get("HTTP_PORT") or "8080"),
  "version": os.environ.get("LV_OUT_VERSION", ""),
}
path = os.path.join(os.environ["STATE_DIR"], "rollback", "manifest.json")
os.makedirs(os.path.dirname(path), exist_ok=True)
with open(path, "w", encoding="utf-8") as f:
    json.dump(obj, f, indent=2)
    f.write("\n")
os.chmod(path, 0o600)
PY
  mkdir -p "$STATE_DIR/rollback"
  # python already created the dir; rewrite in case of race
  lv_log "ROLLBACK manifest written"
}

lv_do_rollback() {
  local manifest="$STATE_DIR/rollback/manifest.json"
  if [[ ! -f "$manifest" ]]; then
    lv_log "ERROR no rollback manifest at $manifest"
    return 11
  fi
  eval "$(python3 - <<PY
import json
j=json.load(open("$manifest", encoding="utf-8"))
def q(v):
    return "'" + str(v).replace("'", "'\\''") + "'"
print("RB_SQL=" + q(j["db_backup"]))
print("RB_JAR=" + q(j["jar"]))
print("RB_DIST=" + q(j.get("dist","")))
PY
)"
  if [[ ! -f "$RB_SQL" || ! -f "$RB_JAR" ]]; then
    lv_log "ERROR rollback files missing (sql=$RB_SQL jar=$RB_JAR)"
    return 11
  fi
  lv_log "ROLLBACK restoring jar and database"
  lv_stop_app || true
  cp -a "$RB_JAR" "$STATE_DIR/app/ruoyi-admin.jar"
  if [[ -f "$RB_DIST" ]]; then
    rm -rf "$STATE_DIR/app/dist"
    tar -C "$STATE_DIR/app" -xzf "$RB_DIST"
  fi
  mysql_root --default-character-set=utf8mb4 --max-allowed-packet=67108864 < "$RB_SQL" \
    || { lv_log "ERROR database restore failed"; return 11; }
  lv_start_app || return 11
  if ! lv_wait_health; then
    lv_log "ERROR health failed after rollback"
    return 11
  fi
  if [[ "$SKIP_WEB" != "1" ]]; then
    if lv_web_ok; then
      LV_OUT_WEB="up"
      lv_log "CHECK ok frontend :$WEB_PORT"
    else
      LV_OUT_WEB="down"
      lv_log "WARN frontend :$WEB_PORT did not return 200"
    fi
  fi
  lv_write_install_json
  lv_log "ROLLBACK ok"
  return 0
}

# RuoYi SysUser of admin / admin123. Compared, never printed as a new password.
LV_STOCK_ADMIN_HASH='$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2'

lv_admin_is_stock() {
  local n
  n="$(mysql_root --batch --skip-column-names "$DB_NAME" -e "SELECT COUNT(*) FROM sys_user WHERE user_name='admin' AND del_flag='0' AND password='${LV_STOCK_ADMIN_HASH}'" 2>/dev/null || echo 0)"
  [[ "${n:-0}" != "0" ]]
}

# Returns 0 if the password is strong enough. Does not log the value.
lv_password_ok() {
  local p="$1" low n
  n="${#p}"
  low="$(printf '%s' "$p" | tr '[:upper:]' '[:lower:]')"
  if [[ "$n" -lt 10 ]]; then
    lv_log "ERROR admin password rejected: need at least 10 characters, with a letter and a digit"
    return 1
  fi
  printf '%s' "$p" | grep -q '[A-Za-z]' || {
    lv_log "ERROR admin password rejected: need a letter and a digit"
    return 1
  }
  printf '%s' "$p" | grep -q '[0-9]' || {
    lv_log "ERROR admin password rejected: need a letter and a digit"
    return 1
  }
  case "$low" in
    admin123|admin1234|admin12345|password|password1|password123|changeme|changeme1|lvheng123|ruoyi123|1234567890|123456789|qwerty123|qwerty1234)
      lv_log "ERROR admin password rejected: that value is a known default"
      return 1
      ;;
  esac
  if [[ "$low" == *admin123* ]]; then
    lv_log "ERROR admin password rejected: it contains the stock default"
    return 1
  fi
  return 0
}

lv_bcrypt() {
  local pw="$1" fat dir hash cp pat entry
  fat="$STATE_DIR/app/ruoyi-admin.jar"
  if [[ ! -f "$fat" ]]; then
    fat="$REPO/ruoyi/ruoyi-admin/target/ruoyi-admin.jar"
  fi
  [[ -f "$fat" ]] || { lv_log "ERROR cannot hash the admin password: backend jar is missing"; return 1; }
  dir="$(mktemp -d)"
  chmod 700 "$dir"
  for pat in 'BOOT-INF/lib/spring-security-crypto-.*\.jar$' 'BOOT-INF/lib/commons-logging-.*\.jar$'; do
    entry="$(unzip -Z1 "$fat" | grep -E "$pat" | head -n 1 || true)"
    if [[ -z "$entry" ]]; then
      rm -rf "$dir"
      lv_log "ERROR cannot hash the admin password: a required library is missing from the jar"
      return 1
    fi
    unzip -p "$fat" "$entry" > "$dir/$(basename "$entry")"
  done
  cp="$(find "$dir" -name '*.jar' | paste -sd: -)"
  cat > "$dir/LvBcrypt.java" <<'JAVA'
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
public class LvBcrypt {
  public static void main(String[] args) throws Exception {
    byte[] buf = System.in.readAllBytes();
    int n = buf.length;
    while (n > 0 && (buf[n - 1] == '\n' || buf[n - 1] == '\r')) n--;
    String pw = new String(buf, 0, n, java.nio.charset.StandardCharsets.UTF_8);
    System.out.print(new BCryptPasswordEncoder().encode(pw));
  }
}
JAVA
  javac -cp "$cp" -d "$dir" "$dir/LvBcrypt.java" >/dev/null 2>&1 || {
    rm -rf "$dir"
    lv_log "ERROR cannot hash the admin password: javac failed"
    return 1
  }
  hash="$(printf '%s' "$pw" | java -cp "$dir:$cp" LvBcrypt 2>/dev/null)" || {
    rm -rf "$dir"
    lv_log "ERROR cannot hash the admin password"
    return 1
  }
  rm -rf "$dir"
  if [[ "$hash" != \$2* ]]; then
    lv_log "ERROR bcrypt did not return a hash"
    return 1
  fi
  printf '%s' "$hash"
}

# Set the admin password when it is still the stock hash, or when RESET_ADMIN=1.
# Plaintext is never logged and never written to a file.
lv_ensure_admin_password() {
  local stock=0 pw hash sql
  if lv_admin_is_stock; then stock=1; fi
  if [[ "$stock" == "0" && "$RESET_ADMIN" != "1" ]]; then
    lv_log "CHECK ok admin password already changed"
    ADMIN_PW=""
    unset LVHENG_ADMIN_PASSWORD
    return 0
  fi
  if [[ "$RESET_ADMIN" == "1" ]]; then
    lv_log "RESET admin password requested"
  else
    lv_log "admin still has the stock password; a new one is required"
  fi
  pw="${ADMIN_PW:-}"
  if [[ -z "$pw" && -t 0 ]]; then
    local pw2
    printf 'New admin password (not echoed): ' >&2
    read -r -s pw || true
    printf '\n' >&2
    printf 'Repeat admin password: ' >&2
    read -r -s pw2 || true
    printf '\n' >&2
    if [[ "$pw" != "$pw2" ]]; then
      unset pw pw2
      lv_log "ERROR the two admin passwords did not match"
      return 12
    fi
    unset pw2
  fi
  if [[ -z "$pw" ]]; then
    lv_log "ERROR no admin password was provided. Re-run with LVHENG_ADMIN_PASSWORD set, or --admin-password. The value is not logged."
    return 12
  fi
  lv_password_ok "$pw" || { unset pw; return 12; }
  hash="$(lv_bcrypt "$pw")" || { unset pw; return 12; }
  unset pw
  ADMIN_PW=""
  unset LVHENG_ADMIN_PASSWORD
  sql="$(mktemp)"
  chmod 600 "$sql"
  printf "UPDATE sys_user SET password='%s', pwd_update_date=NOW() WHERE user_name='admin' AND del_flag='0';\n" "$hash" > "$sql"
  mysql_root --batch "$DB_NAME" < "$sql" || { rm -f "$sql"; lv_log "ERROR could not store the admin password hash"; return 12; }
  rm -f "$sql"
  if lv_admin_is_stock; then
    lv_log "ERROR admin password is still the stock hash after the update"
    return 12
  fi
  lv_log "CHECK ok admin password updated (plaintext was not stored)"
  return 0
}
