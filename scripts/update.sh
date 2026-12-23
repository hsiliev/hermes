#!/usr/bin/env bash
set -euo pipefail

# Hermes update helper
# 1) Pulls repository changes
# 2) Clears Gradle build (gradlew clean)
# 3) Executes existing install-ubuntu.sh (passing through any arguments)

# Source common helpers
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
. "${SCRIPT_DIR}/lib/common.sh"

cd "${REPO_ROOT}"
log "Repository root: ${REPO_ROOT}"

ensure_command git git

current_branch="$(git rev-parse --abbrev-ref HEAD)"
log "Updating repository (branch: ${current_branch})..."

# Fetch and pull latest changes
git fetch --all --prune
if ! git pull --ff-only; then
  warn "Fast-forward pull not possible; attempting rebase pull"
  git pull --rebase
fi

# Clean Gradle build
if [[ -x "${REPO_ROOT}/gradlew" ]]; then
  log "Running Gradle clean..."
  "${REPO_ROOT}/gradlew" --no-daemon clean
else
  warn "gradlew not found or not executable; skipping Gradle clean"
fi

# Run installer
INSTALL_SCRIPT="${REPO_ROOT}/scripts/install-ubuntu.sh"
if [[ -f "${INSTALL_SCRIPT}" ]]; then
  log "Executing installer: ${INSTALL_SCRIPT} $*"
  bash "${INSTALL_SCRIPT}" "$@"
else
  err "Installer script not found at ${INSTALL_SCRIPT}"
  exit 1
fi

log "Update completed successfully."
