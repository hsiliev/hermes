#!/usr/bin/env bash

# Common helpers for Hermes shell scripts
# This file is intended to be sourced from scripts inside the scripts/ directory.

# Colors
GREEN="\033[0;32m"; YELLOW="\033[1;33m"; RED="\033[0;31m"; NC="\033[0m"

# Logging helpers
log()  { echo -e "${GREEN}[INFO]${NC} $*"; }
warn() { echo -e "${YELLOW}[WARN]${NC} $*"; }
err()  { echo -e "${RED}[ERROR]${NC} $*" >&2; }

# Resolve repository root based on the calling script location
# When sourced, BASH_SOURCE[1] is the file that sourced this library.
_hermes_common_resolve_repo_root() {
  local caller_dir
  # Fallback to current file if indexing is not available
  caller_dir="$(cd "$(dirname "${BASH_SOURCE[1]:-${BASH_SOURCE[0]}}")/.." && pwd)"
  printf "%s\n" "$(cd "${caller_dir}/.." && pwd)"
}

# Export REPO_ROOT unless already provided by the environment
if [[ -z "${REPO_ROOT:-}" ]]; then
  export REPO_ROOT
  REPO_ROOT="$(_hermes_common_resolve_repo_root)"
fi

# Small utilities
ensure_command() {
  # ensure_command <cmd> <human-readable>
  local cmd="$1"; shift || true
  local name="${1:-$cmd}"
  if ! command -v "$cmd" >/dev/null 2>&1; then
    err "Required command not found: ${name}"
    return 1
  fi
}
