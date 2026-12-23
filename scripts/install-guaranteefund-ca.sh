#!/usr/bin/env bash
set -euo pipefail

# www.guaranteefund.org sends only its own certificate, not the Sectigo intermediate that signed it, so
# clients that do not fetch missing intermediates (Java, curl) cannot verify the site. This installs that one
# public intermediate into the system trust store (which Ubuntu also copies into Java's), so the insurance
# check can keep full TLS verification. The download is accepted only if it matches the pinned fingerprint.
#
# Overrides, used by the tests: CA_URL, CA_SHA256, CA_DIR, UPDATE_CMD, VERIFY_URL.

CA_URL="${CA_URL:-http://crt.sectigo.com/SectigoPublicServerAuthenticationCADVR36.crt}"
CA_SHA256="${CA_SHA256:-8C:54:C3:34:B6:6B:A4:E4:26:77:2A:F4:A3:F9:13:6C:19:A1:AE:C7:29:FD:B2:8C:53:5C:07:A5:A4:EF:22:E0}"
CA_DIR="${CA_DIR:-/usr/local/share/ca-certificates}"
UPDATE_CMD="${UPDATE_CMD:-update-ca-certificates}"
VERIFY_URL="${VERIFY_URL:-https://www.guaranteefund.org/}"
CA_NAME="sectigo-public-server-ca-dv-r36.crt"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
. "${SCRIPT_DIR}/lib/common.sh"

install_guaranteefund_ca() {
  local tmp der pem actual
  tmp="$(mktemp -d)"
  trap 'rm -rf "${tmp}"' RETURN
  der="${tmp}/ca.der"
  pem="${tmp}/${CA_NAME}"

  log "Downloading the Sectigo intermediate certificate..."
  curl -fsS --max-time 30 -o "${der}" "${CA_URL}"

  actual="$(openssl x509 -inform DER -in "${der}" -noout -fingerprint -sha256 | cut -d= -f2)"
  if [[ "${actual^^}" != "${CA_SHA256^^}" ]]; then
    err "Certificate fingerprint ${actual} does not match the pinned ${CA_SHA256}; not installing it."
    return 1
  fi

  openssl x509 -inform DER -in "${der}" -out "${pem}"
  mkdir -p "${CA_DIR}"
  install -m 0644 "${pem}" "${CA_DIR}/${CA_NAME}"
  ${UPDATE_CMD}
  log "Installed ${CA_NAME}."
}

# Hermes is a Java program, so it is Java's trust store that has to accept the site (Ubuntu's OpenJDK copies the
# system store; a Temurin install would not).
verify_guaranteefund_tls() {
  local tmp ok=true
  tmp="$(mktemp -d)"
  trap 'rm -rf "${tmp}"' RETURN
  cat > "${tmp}/Probe.java" <<'JAVA'
import java.net.URI;
import java.net.http.*;

public class Probe {
    public static void main(String[] args) throws Exception {
        HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(args[0])).method("HEAD",
                HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.discarding());
    }
}
JAVA
  curl -fsS --max-time 30 -o /dev/null "${VERIFY_URL}" || ok=false
  java "${tmp}/Probe.java" "${VERIFY_URL}" || ok=false
  if [[ "${ok}" == true ]]; then
    log "TLS to ${VERIFY_URL} verifies (curl and Java)."
  else
    warn "TLS to ${VERIFY_URL} does not verify; the insurance check will fail until this is fixed."
    return 1
  fi
}

install_guaranteefund_ca
verify_guaranteefund_tls
