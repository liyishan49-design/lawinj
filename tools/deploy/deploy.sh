#!/bin/bash
# One-step 律衡 LawDesk install for Linux.
# Runbook: docs/AI-DEPLOY.md
#   sudo bash tools/deploy/deploy.sh --yes
# Exit codes: 0 ok, 1 usage, 2 environment, 3 mysql/redis, 4 database,
#             5 build, 6 process, 7 health, 12 admin password still stock or rejected.
set -uo pipefail
LV_TOOL=deploy
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lib.sh"
lv_escalate "$@"
lv_defaults

while [[ $# -gt 0 ]]; do
  case "$1" in
    --yes|-y|--non-interactive) YES=1; shift ;;
    --restart) RESTART=1; shift ;;
    --build) BUILD=1; shift ;;
    --skip-build) BUILD=0; shift ;;
    --skip-frontend) SKIP_WEB=1; shift ;;
    --apply-pending) APPLY_PENDING=1; shift ;;
    --state-dir) STATE_DIR="$2"; shift 2 ;;
    --secrets-dir) SECRETS_DIR="$2"; shift 2 ;;
    --http-port) HTTP_PORT="$2"; shift 2 ;;
    --admin-password) ADMIN_PW="$2"; shift 2 ;;
    --reset-admin-password) RESET_ADMIN=1; shift ;;
    --web-port)
      lv_die 1 "the UI and /health share --http-port (default 8080). Do not pass --web-port."
      ;;
    --db-name) DB_NAME="$2"; shift 2 ;;
    --db-user) DB_USER="$2"; shift 2 ;;
    --health-timeout) HEALTH_TIMEOUT="$2"; shift 2 ;;
    --bind) BIND_ADDR="$2"; shift 2 ;;
    -h|--help)
      echo "Usage: sudo bash tools/deploy/deploy.sh --yes [--restart] [--admin-password SECRET] [--reset-admin-password] [--http-port N]"
      echo "Prefer LVHENG_ADMIN_PASSWORD over --admin-password so the value is not in the process list. It is never logged."
      exit 0
      ;;
    *) lv_die 1 "unknown argument: $1" ;;
  esac
done

lv_require_yes
lv_prepare_dirs
lv_discover_tools
lv_lock
lv_check_env
lv_install_packages
lv_start_mysql
lv_start_redis
lv_ensure_secrets
lv_ensure_database
lv_apply_sql || lv_die 4 "database migration failed"
lv_ensure_admin_password || lv_die 12 "admin password was not changed. Refusing to continue while it could still be the stock password."
lv_build

src_sha="$(sha256sum "$JAR_SRC" | awk '{print $1}')"
dst_sha="$(sha256sum "$STATE_DIR/app/ruoyi-admin.jar" 2>/dev/null | awk '{print $1}' || true)"
already=0
if [[ "$RESTART" != "1" && "$SQL_APPLIED_NEW" == "0" && -n "$dst_sha" && "$src_sha" == "$dst_sha" ]]; then
  if lv_health_ok && lv_web_ok; then
    already=1
  fi
fi
if [[ "$already" == "1" ]]; then
  lv_log "DEPLOY already healthy; leaving processes running"
  LV_OUT_HTTP=up; LV_OUT_DB=up; LV_OUT_REDIS=up
  LV_OUT_VERSION="$(HEALTH_BODY="$HEALTH_BODY" python3 -c 'import json,os; j=json.loads(os.environ["HEALTH_BODY"]); d=j.get("data") or j; print(d.get("version",""))')"
  export LV_OUT_HTTP LV_OUT_DB LV_OUT_REDIS LV_OUT_VERSION
else
  if lv_port_open "$HTTP_PORT"; then
    if ! lv_health_ok; then
      lv_die 2 "port $HTTP_PORT is in use and /health is not 律衡. Fix: free the port or pass --http-port."
    fi
    lv_log "RESTART backend to pick up this deploy"
    lv_stop_app
  fi
  lv_sync_runtime
  lv_start_app || lv_die 6 "failed to start the backend process"
  if ! lv_wait_health; then
    lv_die 7 "health check failed. Read $STATE_DIR/logs/backend.console.log and $STATE_DIR/logs/sys-error.log, then run tools/deploy/doctor.sh"
  fi
fi

if [[ "$SKIP_WEB" != "1" ]]; then
  if lv_web_ok; then
    LV_OUT_WEB=up
    lv_log "CHECK ok http://127.0.0.1:$HTTP_PORT/ (UI and /health on this port)"
  else
    LV_OUT_WEB=down
    lv_die 7 "http://127.0.0.1:$HTTP_PORT/ is not the 律衡 UI. Fix: re-run deploy.sh --yes --restart"
  fi
  export LV_OUT_WEB
fi

if lv_admin_is_stock; then
  lv_die 12 "refusing success: the admin password is still the stock password. Re-run with LVHENG_ADMIN_PASSWORD set to a new password (at least 10 characters, a letter and a digit, not admin123). The value is not logged or saved in a file."
fi

lv_write_install_json
lv_log "DEPLOY ok version=${LV_OUT_VERSION:-} url=http://127.0.0.1:$HTTP_PORT/ health=http://127.0.0.1:$HTTP_PORT/health"
lv_log "ASK human: only a license file if they have one, an optional public hostname, and HUOSHAN_API_KEY if they want contract AI."
lv_finish 0 "deployed"
