#!/bin/bash
# Upgrade 律衡: back up DB and runtime, apply migrations, restart, roll back on failure.
#   sudo bash tools/deploy/upgrade.sh --yes
#   sudo bash tools/deploy/upgrade.sh --yes --jar /path/ruoyi-admin.jar --dist /path/dist
#   sudo bash tools/deploy/upgrade.sh --yes --extra-sql /path/hotfix.sql
# Exit 0 ok, 7 unhealthy before upgrade, 8 backup failed,
#      10 upgrade failed and rollback succeeded, 11 rollback failed.
set -uo pipefail
LV_TOOL=upgrade
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lib.sh"
lv_escalate "$@"
lv_defaults
JAR_OVERRIDE=""
DIST_OVERRIDE=""
SOURCE=""
EXTRA_SQL=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --yes|-y|--non-interactive) YES=1; shift ;;
    --jar) JAR_OVERRIDE="$2"; shift 2 ;;
    --dist) DIST_OVERRIDE="$2"; shift 2 ;;
    --source) SOURCE="$2"; shift 2 ;;
    --extra-sql) EXTRA_SQL="$EXTRA_SQL $2"; shift 2 ;;
    --state-dir) STATE_DIR="$2"; shift 2 ;;
    --secrets-dir) SECRETS_DIR="$2"; shift 2 ;;
    --health-timeout) HEALTH_TIMEOUT="$2"; shift 2 ;;
    --apply-pending) APPLY_PENDING=1; shift ;;
    -h|--help)
      echo "Usage: sudo bash tools/deploy/upgrade.sh --yes [--jar FILE] [--dist DIR] [--source DIR] [--extra-sql FILE] [--health-timeout N]"
      exit 0
      ;;
    *) lv_die 1 "unknown argument: $1" ;;
  esac
done

lv_require_yes
lv_prepare_dirs
lv_discover_tools
lv_lock
export EXTRA_SQL

if [[ ! -f "$INSTALL_JSON" ]]; then
  lv_die 2 "no install at $INSTALL_JSON. Fix: run deploy.sh --yes first."
fi
lv_load_install || lv_die 2 "cannot read $INSTALL_JSON"
lv_start_mysql
lv_start_redis
lv_ensure_secrets
lv_ensure_database
if ! lv_health_ok; then
  lv_die 7 "refusing to upgrade because /health is not ok. Fix: bash tools/deploy/doctor.sh, or bash tools/deploy/rollback.sh --yes"
fi
LV_OUT_VERSION="$(HEALTH_BODY="$HEALTH_BODY" python3 -c 'import json,os; j=json.loads(os.environ["HEALTH_BODY"]); d=j.get("data") or j; print(d.get("version",""))')"
export LV_OUT_VERSION

stamp="$(date +%Y%m%d-%H%M%S)"
sql_backup="$STATE_DIR/backups/lvheng-$stamp.sql"
rel_dir="$STATE_DIR/releases/$stamp"
lv_backup_db "$sql_backup" || lv_die 8 "database backup failed; upgrade was not started"
lv_snapshot_runtime "$rel_dir" || lv_die 8 "runtime snapshot failed; upgrade was not started"
lv_write_rollback_manifest "$rel_dir" "$sql_backup"

upgrade_fail() {
  local why="$1"
  lv_log "UPGRADE failed ($why); rolling back to $rel_dir"
  if lv_do_rollback; then
    lv_finish 10 "upgrade failed; rollback succeeded"
  fi
  lv_finish 11 "upgrade failed; rollback failed. Restore manually from $sql_backup and $rel_dir"
}

if [[ -n "$SOURCE" ]]; then
  if [[ ! -d "$SOURCE" ]]; then
    upgrade_fail "source directory missing: $SOURCE"
  fi
  REPO="$SOURCE"
  export REPO
  MANIFEST="$REPO/tools/deploy/sql-manifest.txt"
  if [[ ! -f "$MANIFEST" ]]; then
    MANIFEST="$DEPLOY_DIR/sql-manifest.txt"
  fi
fi

lv_stop_app || true
lv_apply_sql || upgrade_fail "migration failed"

if [[ -n "$JAR_OVERRIDE" ]]; then
  [[ -f "$JAR_OVERRIDE" ]] || upgrade_fail "jar not found: $JAR_OVERRIDE"
  cp -a "$JAR_OVERRIDE" "$STATE_DIR/app/ruoyi-admin.jar" || upgrade_fail "could not copy jar"
elif [[ -n "$SOURCE" ]]; then
  src_jar="$SOURCE/ruoyi/ruoyi-admin/target/ruoyi-admin.jar"
  if [[ ! -f "$src_jar" ]]; then
    (cd "$SOURCE/ruoyi" && mvn -DskipTests package) || upgrade_fail "build failed in $SOURCE"
  fi
  cp -a "$src_jar" "$STATE_DIR/app/ruoyi-admin.jar" || upgrade_fail "could not copy built jar"
else
  if [[ -f "$REPO/ruoyi/ruoyi-admin/target/ruoyi-admin.jar" ]]; then
    cp -a "$REPO/ruoyi/ruoyi-admin/target/ruoyi-admin.jar" "$STATE_DIR/app/ruoyi-admin.jar" || upgrade_fail "could not copy repo jar"
  fi
fi

if [[ -n "$DIST_OVERRIDE" ]]; then
  [[ -f "$DIST_OVERRIDE/index.html" ]] || upgrade_fail "dist has no index.html: $DIST_OVERRIDE"
  rm -rf "$STATE_DIR/app/dist.next"
  cp -a "$DIST_OVERRIDE" "$STATE_DIR/app/dist.next" || upgrade_fail "could not copy dist"
  rm -rf "$STATE_DIR/app/dist"
  mv "$STATE_DIR/app/dist.next" "$STATE_DIR/app/dist"
elif [[ -n "$SOURCE" && -f "$SOURCE/ruoyi-ui/dist/index.html" ]]; then
  rm -rf "$STATE_DIR/app/dist.next"
  cp -a "$SOURCE/ruoyi-ui/dist" "$STATE_DIR/app/dist.next"
  rm -rf "$STATE_DIR/app/dist"
  mv "$STATE_DIR/app/dist.next" "$STATE_DIR/app/dist"
fi

lv_start_app || upgrade_fail "process did not start"
if ! lv_wait_health; then
  upgrade_fail "health check failed"
fi
if [[ "$SKIP_WEB" != "1" ]]; then
  if lv_web_ok; then
    LV_OUT_WEB=up
    export LV_OUT_WEB
    lv_log "CHECK ok frontend :$WEB_PORT"
  else
    upgrade_fail "frontend health failed"
  fi
fi
lv_write_install_json
lv_log "UPGRADE ok version=${LV_OUT_VERSION:-}"
lv_finish 0 "upgraded"
