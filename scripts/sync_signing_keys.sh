#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# sync_signing_keys.sh
# Generates (if absent) a shared Android RSA-2048 .jks keystore and extracts
# matching private.pem + certificate.pem for Xiaomi Vela Quick App (.rpk).
# Verifies 100% SHA-256 certificate fingerprint match between Android & Vela.
# ==============================================================================

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SIGNING_DIR="${REPO_ROOT}/signing"
KEYSTORE_PROPERTIES="${SIGNING_DIR}/keystore.properties"

if [[ -f "${KEYSTORE_PROPERTIES}" ]]; then
  # shellcheck disable=SC1090
  source "${KEYSTORE_PROPERTIES}"
fi

KEYSTORE_PATH="${KEYSTORE_PATH:-${SIGNING_DIR}/mibandnav.jks}"
KEY_ALIAS="${KEY_ALIAS:-mibandnav}"
STORE_PASSWORD="${STORE_PASSWORD:-mibandnav_dev_store_pass}"
KEY_PASSWORD="${KEY_PASSWORD:-mibandnav_dev_key_pass}"
DNAME="${DNAME:-CN=MiBandNav, OU=Personal, O=VectorNav, L=HoChiMinh, ST=HCMC, C=VN}"

VELA_DEBUG_SIGN_DIR="${REPO_ROOT}/miband-vela/sign/debug"
VELA_RELEASE_SIGN_DIR="${REPO_ROOT}/miband-vela/sign/release"

require_command() {
  local cmd="$1"
  if ! command -v "${cmd}" >/dev/null 2>&1; then
    echo "[ERROR] Missing required command: ${cmd}. Please install JDK (keytool) and OpenSSL." >&2
    exit 1
  fi
}

require_command keytool
require_command openssl

mkdir -p "${SIGNING_DIR}" "${VELA_DEBUG_SIGN_DIR}" "${VELA_RELEASE_SIGN_DIR}"

if [[ ! -f "${KEYSTORE_PATH}" ]]; then
  echo "[1/4] Keystore not found at ${KEYSTORE_PATH}. Generating new RSA 2048-bit .jks keystore..."
  keytool -genkeypair \
    -v \
    -keystore "${KEYSTORE_PATH}" \
    -storetype JKS \
    -keyalg RSA \
    -keysize 2048 \
    -validity 9125 \
    -alias "${KEY_ALIAS}" \
    -storepass "${STORE_PASSWORD}" \
    -keypass "${KEY_PASSWORD}" \
    -dname "${DNAME}" >/dev/null 2>&1
  echo "      Created: ${KEYSTORE_PATH}"
else
  echo "[1/4] Using existing keystore: ${KEYSTORE_PATH}"
fi

TMP_DIR="$(mktemp -d)"
cleanup() {
  rm -rf "${TMP_DIR}"
}
trap cleanup EXIT

TMP_P12="${TMP_DIR}/shared.p12"
TMP_PRIVATE_PEM="${TMP_DIR}/private.pem"
TMP_CERT_PEM="${TMP_DIR}/certificate.pem"

echo "[2/4] Converting JKS -> temporary PKCS#12..."
keytool -importkeystore \
  -srckeystore "${KEYSTORE_PATH}" \
  -srcstoretype JKS \
  -srcstorepass "${STORE_PASSWORD}" \
  -srcalias "${KEY_ALIAS}" \
  -srckeypass "${KEY_PASSWORD}" \
  -destkeystore "${TMP_P12}" \
  -deststoretype PKCS12 \
  -deststorepass "${STORE_PASSWORD}" \
  -destkeypass "${STORE_PASSWORD}" \
  -noprompt >/dev/null 2>&1

echo "[3/4] Extracting private.pem and certificate.pem for Xiaomi Vela Quick App..."
# [UNVERIFIED] Verify whether your installed aiot-toolkit requires PKCS#8 unencrypted private.pem (standard for Quick App CLI).
openssl pkcs12 \
  -in "${TMP_P12}" \
  -passin "pass:${STORE_PASSWORD}" \
  -nocerts \
  -nodes \
  -out "${TMP_PRIVATE_PEM}" >/dev/null 2>&1

openssl pkcs12 \
  -in "${TMP_P12}" \
  -passin "pass:${STORE_PASSWORD}" \
  -clcerts \
  -nokeys \
  -out "${TMP_CERT_PEM}" >/dev/null 2>&1

# Strip bag attributes so Vela build tools receive clean PEM blocks.
openssl pkey -in "${TMP_PRIVATE_PEM}" -out "${VELA_RELEASE_SIGN_DIR}/private.pem"
openssl x509 -in "${TMP_CERT_PEM}" -out "${VELA_RELEASE_SIGN_DIR}/certificate.pem"

cp "${VELA_RELEASE_SIGN_DIR}/private.pem" "${VELA_DEBUG_SIGN_DIR}/private.pem"
cp "${VELA_RELEASE_SIGN_DIR}/certificate.pem" "${VELA_DEBUG_SIGN_DIR}/certificate.pem"
chmod 600 "${VELA_RELEASE_SIGN_DIR}/private.pem" "${VELA_DEBUG_SIGN_DIR}/private.pem"

echo "[4/4] Verifying SHA-256 certificate fingerprints..."
JKS_SHA256="$(
  keytool -list -v \
    -keystore "${KEYSTORE_PATH}" \
    -storepass "${STORE_PASSWORD}" \
    -alias "${KEY_ALIAS}" \
  | awk -F'SHA256: ' '/SHA256:/ {print $2; exit}' \
  | tr -d '[:space:]' \
  | tr '[:lower:]' '[:upper:]'
)"

PEM_SHA256="$(
  openssl x509 -in "${VELA_RELEASE_SIGN_DIR}/certificate.pem" -noout -fingerprint -sha256 \
  | awk -F'=' '{print $2}' \
  | tr -d '[:space:]' \
  | tr '[:lower:]' '[:upper:]'
)"

echo "      Android JKS SHA-256 : ${JKS_SHA256}"
echo "      Vela PEM    SHA-256 : ${PEM_SHA256}"

if [[ -z "${JKS_SHA256}" || "${JKS_SHA256}" != "${PEM_SHA256}" ]]; then
  echo "[ERROR] Certificate SHA-256 fingerprint mismatch! Aborting." >&2
  exit 1
fi

echo "[OK] MATCH: SHA-256 fingerprints are identical."
echo "     Android keystore : ${KEYSTORE_PATH}"
echo "     Vela debug PEMs  : ${VELA_DEBUG_SIGN_DIR}/{private.pem,certificate.pem}"
echo "     Vela release PEMs: ${VELA_RELEASE_SIGN_DIR}/{private.pem,certificate.pem}"
