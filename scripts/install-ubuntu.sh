#!/usr/bin/env bash
set -euo pipefail

# Hermes installer for Ubuntu
# - Installs Java 25 (OpenJDK if available, otherwise Temurin 25)
# - Provisions /opt/hermes and /etc/hermes
# - Installs systemd unit from this repository's hermes.service
# - Provisions application's JAR (from CLI arg, or builds via Gradle if possible)
# - Installs Caddy (reverse proxy) and merges the repo Caddyfile into /etc/caddy/Caddyfile
#   (as a managed block, preserving blocks managed by other projects)
# - Trusts the Sectigo intermediate that www.guaranteefund.org forgets to send (scripts/install-guaranteefund-ca.sh)
# - Installs Certbot (Let's Encrypt client) for optional manual certificate management

HERMES_USER="hermes"
HERMES_GROUP="hermes"
INSTALL_DIR="/opt/hermes"
CONF_DIR="/etc/hermes"
SERVICE_NAME="hermes.service"
SERVICE_INSTALL_PATH="/etc/systemd/system/${SERVICE_NAME}"

# Source common helpers (colors, logging, REPO_ROOT resolution)
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
. "${SCRIPT_DIR}/lib/common.sh"

require_root() {
  if [[ ${EUID:-$(id -u)} -ne 0 ]]; then
    err "This script must be run as root (or via sudo)."
    exit 1
  fi
}

ensure_apt() {
  if ! command -v apt-get >/dev/null 2>&1; then
    err "This installer supports Ubuntu/Debian with apt-get."
    exit 1
  fi
}

apt_install() {
  DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends "$@"
}

install_java25() {
  log "Installing Java 25..."
  if apt_install openjdk-25-jdk; then
    log "Installed OpenJDK 25 via Ubuntu repositories."
  else
    warn "openjdk-25-jdk not available. Falling back to Eclipse Temurin 25."
    apt_install wget gpg apt-transport-https ca-certificates
    if [[ ! -f /usr/share/keyrings/adoptium.gpg ]]; then
      wget -qO- https://packages.adoptium.net/artifactory/api/gpg/key/public \
        | gpg --dearmor -o /usr/share/keyrings/adoptium.gpg
    fi
    . /etc/os-release
    echo "deb [signed-by=/usr/share/keyrings/adoptium.gpg] https://packages.adoptium.net/artifactory/deb ${VERSION_CODENAME} main" \
      > /etc/apt/sources.list.d/adoptium.list
    apt-get update -y
    apt_install temurin-25-jdk
  fi

  if ! command -v java >/dev/null 2>&1; then
    err "Java not found after installation. Aborting."
    exit 1
  fi

  JAVA_VER=$(java -version 2>&1 | head -n1)
  log "Java installed: ${JAVA_VER}"
}

# The insurance site sends an incomplete certificate chain; trust its (public) intermediate so the check can
# verify TLS. Not fatal: without it only the insurance check fails, and it says why in the log.
install_guaranteefund_ca() {
  "${SCRIPT_DIR}/install-guaranteefund-ca.sh" || warn "Could not set up TLS trust for guaranteefund.org (see above)."
}

# Install Certbot (Let's Encrypt client)
# Note: Caddy can automatically provision TLS certificates via ACME.
# Certbot is installed for users who prefer manual/alternate certificate management.
install_certbot() {
  log "Installing Certbot (Let's Encrypt client)..."
  apt_install certbot || warn "Failed to install certbot from apt repositories."
}

# Write the repo Caddyfile into the system Caddyfile as a marked block, so that
# configuration managed by other projects (e.g. Photina's
# "# BEGIN PHOTINA MANAGED" block) survives Hermes updates.
merge_caddyfile() {
  local src="$1" dst="$2"
  local start='# BEGIN HERMES MANAGED' end='# END HERMES MANAGED'
  local block existing merged others before after tmp
  block="$(printf '%s\n%s\n%s' "${start}" "$(<"${src}")" "${end}")"

  if [[ -f "${dst}" ]]; then
    existing="$(<"${dst}")"
    if [[ "${existing}" == *"${start}"* && "${existing}" == *"${end}"* ]]; then
      before="${existing%%"${start}"*}"
      after="${existing#*"${start}"}"
      after="${after#*"${end}"}"
      merged="${before}${block}${after}"
    else
      # Older installs overwrote the whole file without markers. Keep only the
      # blocks managed by other projects and back up everything else.
      local backup
      backup="${dst}.bak.$(date +%Y%m%d%H%M%S)"
      cp -p "${dst}" "${backup}"
      warn "No Hermes markers in ${dst}; backed it up to ${backup}"
      others="$(awk '/^# BEGIN .* MANAGED$/{keep=1} keep{print} /^# END .* MANAGED$/{keep=0}' "${dst}")"
      merged="${block}"
      if [[ -n "${others}" ]]; then
        merged+=$'\n\n'"${others}"
      fi
    fi
  else
    merged="${block}"
  fi

  tmp="$(mktemp "${dst}.XXXXXX")"
  printf '%s\n' "${merged}" > "${tmp}"
  install -o root -g root -m 0644 "${tmp}" "${dst}"
  rm -f "${tmp}"
}

# Install Caddy web server (reverse proxy) using official repository
# Reference: https://caddyserver.com/docs/install (Debian/Ubuntu)
install_caddy() {
  log "Installing Caddy (reverse proxy)..."

  # Prerequisites for adding external APT repo
  apt_install debian-keyring debian-archive-keyring apt-transport-https curl gnupg

  # Add Caddy stable repo (Cloudsmith)
  if [[ ! -f /usr/share/keyrings/caddy-stable-archive-keyring.gpg ]]; then
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' \
      | gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
  fi
  if [[ ! -f /etc/apt/sources.list.d/caddy-stable.list ]]; then
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' \
      > /etc/apt/sources.list.d/caddy-stable.list
  fi

  chmod o+r /usr/share/keyrings/caddy-stable-archive-keyring.gpg || true
  chmod o+r /etc/apt/sources.list.d/caddy-stable.list || true

  apt-get update -y
  apt_install caddy

  # Deploy Caddyfile from repo if present
  local caddy_src="${REPO_ROOT}/Caddyfile"
  local caddy_dst="/etc/caddy/Caddyfile"
  if [[ -f "${caddy_src}" ]]; then
    log "Merging Caddyfile from ${caddy_src} into ${caddy_dst}"
    merge_caddyfile "${caddy_src}" "${caddy_dst}"
  else
    warn "No Caddyfile found at ${caddy_src}. Skipping Caddyfile deployment."
  fi

  # Enable and reload Caddy to apply configuration
  systemctl enable --now caddy || true
  systemctl reload caddy || systemctl restart caddy || true
  systemctl --no-pager --full status caddy || true
}

show_dns_instructions() {
  echo
  echo "============================================================"
  echo "DNS configuration instructions"
  echo "============================================================"

  # Determine domain from Caddyfile if available
  local caddy_src="${REPO_ROOT}/Caddyfile"
  local domain=""
  if [[ -f "${caddy_src}" ]]; then
    # Take the first non-comment site label before '{'
    domain=$(grep -E '^[^#].*\{' "${caddy_src}" | head -n1 | sed -E 's/\s*\{.*$//' | awk '{print $1}')
  fi
  if [[ -z "${domain}" ]]; then
    domain="your-domain.example.com"
  fi

  # Detect public IP addresses (best-effort)
  local pub_ip4="" pub_ip6=""
  pub_ip4=$(curl -4 -s https://ifconfig.me 2>/dev/null || true)
  pub_ip6=$(curl -6 -s https://ifconfig.me 2>/dev/null || true)
  if [[ -z "${pub_ip4}" ]]; then
    pub_ip4=$(hostname -I 2>/dev/null | awk '{print $1}' || true)
  fi

  echo "- Point your domain to this server:"
  echo "  • Create an A record:   ${domain}  ->  ${pub_ip4:-<your-server-ipv4>}"
  if [[ -n "${pub_ip6}" ]]; then
    echo "  • (Optional) AAAA:      ${domain}  ->  ${pub_ip6}"
  else
    echo "  • (Optional) AAAA:      ${domain}  ->  <your-server-ipv6>"
  fi
  echo
  echo "Notes:"
  echo "- After DNS propagates, Caddy will automatically request and renew TLS certificates via Let's Encrypt."
  echo "- No extra steps are required for HTTPS when using Caddy."
  echo "- Certbot is also installed if you prefer to obtain certificates manually (advanced):"
  echo "    sudo systemctl stop caddy"
  echo "    sudo certbot certonly --standalone -d ${domain}"
  echo "    # Then configure Caddy to use the obtained certificate files (if desired) and start Caddy again:"
  echo "    sudo systemctl start caddy"
  echo "============================================================"
  echo
}

provision_users_dirs() {
  log "Creating user/group and directories..."
  if ! getent group "${HERMES_GROUP}" >/dev/null; then
    groupadd --system "${HERMES_GROUP}"
  fi
  if ! id -u "${HERMES_USER}" >/dev/null 2>&1; then
    useradd --system --gid "${HERMES_GROUP}" --home "${INSTALL_DIR}" --create-home --shell /usr/sbin/nologin "${HERMES_USER}"
  fi

  mkdir -p "${INSTALL_DIR}" "${CONF_DIR}"
  chown -R "${HERMES_USER}:${HERMES_GROUP}" "${INSTALL_DIR}" "${CONF_DIR}"

  # Create a default env file if none exists
  if [[ ! -f "${CONF_DIR}/hermes.env" ]]; then
    cat > "${CONF_DIR}/hermes.env" <<'EOF'
SPRING_PROFILES_ACTIVE=production

#JAVA_OPTS=-Xms512m -Xmx1024m

# Server port (default: 8080)
#SERVER_PORT=8080

# Password reset and email links URL
BASE_URL=https://hermes.hsiliev.com

# Override if needed
#MAIL_HOST=smtp.gmail.com
#MAIL_PORT=587
#MAIL_USERNAME=you@example.com

# This one is mandatory
MAIL_PASSWORD=
EOF
  fi
  chown "${HERMES_USER}:${HERMES_GROUP}" "${CONF_DIR}/hermes.env"
  chmod 0640 "${CONF_DIR}/hermes.env"
}

install_service() {
  local service_src
  service_src="${REPO_ROOT}/hermes.service"

  if [[ -n "${HERMES_SERVICE_PATH:-}" ]]; then
    service_src="${HERMES_SERVICE_PATH}"
  fi

  if [[ ! -f "${service_src}" ]]; then
    err "Could not find hermes.service at ${service_src}. Set HERMES_SERVICE_PATH to override."
    exit 1
  fi

  log "Installing systemd service from ${service_src} -> ${SERVICE_INSTALL_PATH}"
  install -o root -g root -m 0644 "${service_src}" "${SERVICE_INSTALL_PATH}"
  systemctl daemon-reload
  systemctl enable "${SERVICE_NAME}"
}

copy_or_build_jar() {
  local jar_src=""; local provided="${1:-}"

  if [[ -n "${provided}" ]]; then
    if [[ -f "${provided}" ]]; then
      jar_src="${provided}"
    else
      err "Provided JAR path does not exist: ${provided}"
      exit 1
    fi
  else
    # Try to locate a built jar in the repo
    if compgen -G "${REPO_ROOT}/build/libs/*.jar" > /dev/null; then
      jar_src=$(find "${REPO_ROOT}/build/libs" -maxdepth 1 -type f -name '*.jar' -printf '%T@ %p\n' | sort -nr | head -n1 | cut -d' ' -f2-)
    elif [[ -x "${REPO_ROOT}/gradlew" ]]; then
      log "No JAR provided. Attempting to build with Gradle wrapper (bootJar)..."
      (cd "${REPO_ROOT}" && ./gradlew -q bootJar)
      jar_src=$(find "${REPO_ROOT}/build/libs" -maxdepth 1 -type f -name '*.jar' -printf '%T@ %p\n' | sort -nr | head -n1 | cut -d' ' -f2- || true)
    fi
  fi

  if [[ -z "${jar_src}" ]]; then
    err "Could not find or build the application's JAR. Provide a path as the first argument."
    exit 1
  fi

  log "Provisioning application JAR: ${jar_src} -> ${INSTALL_DIR}/hermes.jar"
  install -o "${HERMES_USER}" -g "${HERMES_GROUP}" -m 0644 "${jar_src}" "${INSTALL_DIR}/hermes.jar"
}

start_service() {
  log "Starting (or restarting) ${SERVICE_NAME}..."
  systemctl restart "${SERVICE_NAME}" || systemctl start "${SERVICE_NAME}"
  systemctl --no-pager --full status "${SERVICE_NAME}" || true
}

main() {
  local jar_arg="${1:-}"
  require_root
  ensure_apt

  log "Updating apt package index..."
  apt-get update -y

  install_java25
  install_certbot
  install_caddy
  install_guaranteefund_ca
  provision_users_dirs
  install_service
  copy_or_build_jar "${jar_arg}"
  start_service

  log "Installation complete. Logs: journalctl -u ${SERVICE_NAME} -f"

  # Show DNS guidance for the reverse proxy / TLS setup
  show_dns_instructions
}

main "$@"
