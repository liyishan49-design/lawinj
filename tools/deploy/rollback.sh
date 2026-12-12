#!/bin/bash
# Roll back to the snapshot and database backup taken by the last upgrade.sh.
#   sudo bash tools/deploy/rollback.sh --yes
# Exit 0 restored, 1 usage, 11 restore failed.
set -uo pipefail
LV_TOOL=rollback
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lib.sh"
lv_escalate "$@"
lv_defaults

while [[ $# -gt 0 ]]; do
  case "$1" in
    --yes|-y|--non-interactive) YES=1; shift ;;
    --state-dir) STATE_DIR="$2"; shift 2 ;;
    --secrets-dir) SECRETS_DIR="$2"; shift 2 ;;
    --health-timeout) HEALTH_TIMEOUT="$2"; shift 2 ;;
    -h|--help)
      echo "Usage: sudo bash tools/deploy/rollback.sh --yes"
      exit 0
      ;;
    *) lv_die 1 "unknown argument: $1" ;;
  esac
done

lv_require_yes
lv_prepare_dirs
lv_lock
lv_start_mysql || true
lv_ensure_secrets
if [[ ! -f "$ROOT_CNF" ]]; then
  lv_die 11 "missing $ROOT_CNF. Cannot restore the database."
fi
if lv_do_rollback; then
  lv_finish 0 "rolled back"
fi
lv_finish 11 "rollback failed"
