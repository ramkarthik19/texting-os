#!/usr/bin/env bash
# Texting OS installer for Raspberry Pi OS Lite (64-bit).
# Safe to re-run: preserves secrets, administrator state and database contents.
set -Eeuo pipefail
umask 077

REPO_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
VERSION="$(tr -d '[:space:]' < "${REPO_ROOT}/VERSION")"
APP_ROOT="/opt/texting"
RELEASE_DIR="${APP_ROOT}/releases/${VERSION}"
CURRENT_LINK="${APP_ROOT}/current"
CONFIG_DIR="/etc/texting"
DATA_DIR="/var/lib/texting"
ENV_FILE="${CONFIG_DIR}/texting.env"
DB_PASSWORD_FILE="${CONFIG_DIR}/db-password"
SETUP_TOKEN_FILE="${DATA_DIR}/setup.token"
SERVICE_FILE="/etc/systemd/system/texting.service"
LOG_FILE="/var/log/texting-install.log"

if [[ "${1:-}" == "--help" ]]; then
  cat <<'HELP'
Texting OS installer

Usage:
  sudo ./install.sh          Install or safely repair Texting OS
  ./install.sh --help        Show this help

Requirements:
  Raspberry Pi 4, Raspberry Pi OS Lite 64-bit, ARM64, systemd and apt.
The installer does not alter Wi-Fi, SSH, router, firewall or OS update policy.
HELP
  exit 0
fi

log() { printf '[%s] %s\n' "$(date -u +%FT%TZ)" "$*" | tee -a "$LOG_FILE"; }
die() { log "ERROR: $*"; exit 1; }
need_root() { [[ "${EUID}" -eq 0 ]] || die "Run with: sudo bash install.sh"; }
command -v tee >/dev/null 2>&1 || { echo "tee is required" >&2; exit 1; }
touch "$LOG_FILE" 2>/dev/null || true

need_root
[[ -f "${REPO_ROOT}/stage-texting/00-texting/files/app/main.py" ]] || die "Run this installer from the Texting OS repository root."
[[ -n "$VERSION" && "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "VERSION must be a semantic version such as 0.1.0."
[[ -r /etc/os-release ]] || die "Cannot identify the operating system."
# shellcheck disable=SC1091
. /etc/os-release
[[ "${ID:-}" == "raspbian" || "${ID:-}" == "debian" ]] || die "Unsupported OS ID '${ID:-unknown}'. Use Raspberry Pi OS Lite 64-bit."
[[ "$(dpkg --print-architecture)" == "arm64" ]] || die "Unsupported architecture. A 64-bit ARM OS (arm64) is required."
[[ -r /proc/device-tree/model ]] || die "Cannot identify Raspberry Pi hardware."
MODEL="$(tr -d '\0' < /proc/device-tree/model)"
[[ "$MODEL" == *"Raspberry Pi 4"* ]] || die "This release currently supports Raspberry Pi 4 only (detected: $MODEL)."
[[ -x /usr/bin/apt-get && -x /usr/bin/systemctl ]] || die "apt and systemd are required."
[[ "$(id -u)" -eq 0 ]] || die "Root privileges are required."

log "Preflight passed: $MODEL; ${PRETTY_NAME:-Debian}; arm64."
log "This installer will install PostgreSQL and Python dependencies and create the Texting OS service."
log "It will NOT modify networking, SSH, firewall rules or OS unattended-upgrade settings."
if [[ -t 0 ]]; then
  read -r -p "Continue? [y/N] " answer
  [[ "$answer" == "y" || "$answer" == "Y" ]] || die "Cancelled by operator."
else
  [[ "${TEXTING_INSTALL_CONFIRM:-}" == "yes" ]] || die "Non-interactive install requires TEXTING_INSTALL_CONFIRM=yes."
fi

export DEBIAN_FRONTEND=noninteractive
log "Installing required OS packages."
apt-get update
apt-get install -y --no-install-recommends python3 python3-venv postgresql postgresql-contrib ca-certificates curl openssl rsync

log "Creating service account and persistent directories."
if ! id texting >/dev/null 2>&1; then
  useradd --system --home-dir "$APP_ROOT" --create-home --shell /usr/sbin/nologin texting
fi
install -d -o root -g root -m 0755 "$APP_ROOT" "$APP_ROOT/releases"
install -d -o root -g root -m 0755 "$CONFIG_DIR"
install -d -o texting -g texting -m 0750 "$DATA_DIR"
install -d -o root -g root -m 0755 "$RELEASE_DIR"

if [[ ! -s "$DB_PASSWORD_FILE" && -s "$ENV_FILE" ]]; then
  die "Existing installation has config but no database password file. Refusing to rotate credentials automatically; restore /etc/texting/db-password from backup."
fi
if [[ ! -s "$DB_PASSWORD_FILE" ]]; then
  openssl rand -hex 32 > "${DB_PASSWORD_FILE}.tmp"
  chown root:root "${DB_PASSWORD_FILE}.tmp"
  chmod 0600 "${DB_PASSWORD_FILE}.tmp"
  mv -f "${DB_PASSWORD_FILE}.tmp" "$DB_PASSWORD_FILE"
fi
DB_PASSWORD="$(cat "$DB_PASSWORD_FILE")"
[[ "$DB_PASSWORD" =~ ^[0-9a-f]{64}$ ]] || die "Stored database password is malformed; refusing to overwrite it."

if [[ ! -s "$ENV_FILE" ]]; then
  APP_SECRET="$(openssl rand -hex 48)"
  cat > "${ENV_FILE}.tmp" <<ENV
TEXTING_DATABASE_URL=postgresql+psycopg://texting_app:${DB_PASSWORD}@127.0.0.1:5432/texting
TEXTING_SECRET_KEY=${APP_SECRET}
TEXTING_HOST=0.0.0.0
TEXTING_PORT=8080
TEXTING_SETUP_TOKEN_FILE=${SETUP_TOKEN_FILE}
ENV
  chown root:texting "${ENV_FILE}.tmp"
  chmod 0640 "${ENV_FILE}.tmp"
  mv -f "${ENV_FILE}.tmp" "$ENV_FILE"
else
  grep -q '^TEXTING_DATABASE_URL=' "$ENV_FILE" || die "Existing config is missing TEXTING_DATABASE_URL; refusing to replace it."
  grep -q '^TEXTING_SECRET_KEY=' "$ENV_FILE" || die "Existing config is missing TEXTING_SECRET_KEY; refusing to replace it."
fi

if [[ ! -s "$SETUP_TOKEN_FILE" ]]; then
  openssl rand -hex 32 > "${SETUP_TOKEN_FILE}.tmp"
  chown root:texting "${SETUP_TOKEN_FILE}.tmp"
  chmod 0640 "${SETUP_TOKEN_FILE}.tmp"
  mv -f "${SETUP_TOKEN_FILE}.tmp" "$SETUP_TOKEN_FILE"
fi

log "Preparing PostgreSQL database and restricted application role."
systemctl enable --now postgresql
runuser -u postgres -- psql -v ON_ERROR_STOP=1 -v db_password="$DB_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE texting_app LOGIN PASSWORD %L', :'db_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'texting_app') \gexec
SELECT format('ALTER ROLE texting_app WITH LOGIN PASSWORD %L', :'db_password') \gexec
SQL
if ! runuser -u postgres -- psql -tAc "SELECT 1 FROM pg_database WHERE datname='texting'" | grep -q 1; then
  runuser -u postgres -- createdb --owner=texting_app texting
else
  runuser -u postgres -- psql -v ON_ERROR_STOP=1 -c "ALTER DATABASE texting OWNER TO texting_app"
fi

log "Installing application release ${VERSION}."
rsync -a --delete --chown=root:texting "${REPO_ROOT}/stage-texting/00-texting/files/app/" "${RELEASE_DIR}/app/"
python3 -m venv "${RELEASE_DIR}/venv"
"${RELEASE_DIR}/venv/bin/pip" install --disable-pip-version-check --no-cache-dir -r "${RELEASE_DIR}/app/requirements.txt"
chown -R root:texting "$RELEASE_DIR"
find "$RELEASE_DIR" -type d -exec chmod 0750 {} +
find "$RELEASE_DIR" -type f -exec chmod 0640 {} +
chmod 0750 "${RELEASE_DIR}/venv/bin/python" "${RELEASE_DIR}/venv/bin/uvicorn" 2>/dev/null || true
ln -sfn "$RELEASE_DIR" "${CURRENT_LINK}.new"
mv -Tf "${CURRENT_LINK}.new" "$CURRENT_LINK"

log "Installing hardened systemd service."
cat > "$SERVICE_FILE" <<'UNIT'
[Unit]
Description=Texting OS administration server
Wants=network-online.target
After=network-online.target postgresql.service
Requires=postgresql.service

[Service]
Type=simple
User=texting
Group=texting
WorkingDirectory=/opt/texting/current/app
EnvironmentFile=/etc/texting/texting.env
ExecStart=/opt/texting/current/venv/bin/uvicorn --app-dir /opt/texting/current/app main:app --host=${TEXTING_HOST} --port=${TEXTING_PORT}
Restart=on-failure
RestartSec=5
TimeoutStopSec=20
UMask=0027
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true
ReadWritePaths=/var/lib/texting
ProtectKernelTunables=true
ProtectKernelModules=true
ProtectControlGroups=true
LockPersonality=true
RestrictSUIDSGID=true

[Install]
WantedBy=multi-user.target
UNIT
chmod 0644 "$SERVICE_FILE"
chown root:root "$ENV_FILE" "$DB_PASSWORD_FILE" "$SERVICE_FILE"
chmod 0640 "$ENV_FILE"
chmod 0600 "$DB_PASSWORD_FILE"
systemctl daemon-reload
systemctl enable --now texting.service

log "Waiting for application health endpoint."
healthy=0
for _ in $(seq 1 30); do
  if curl --fail --silent --max-time 2 http://127.0.0.1:8080/api/v1/health >/dev/null; then
    healthy=1
    break
  fi
  sleep 2
done
if [[ "$healthy" -ne 1 ]]; then
  systemctl --no-pager --full status texting.service || true
  die "Texting OS did not become healthy. Inspect: journalctl -u texting.service -n 100"
fi

log "Installation completed successfully."
cat <<SUMMARY

Texting OS ${VERSION} is installed.
Dashboard: http://texting-os.local:8080 (or the Pi's LAN IP)
First-run token: sudo cat ${SETUP_TOKEN_FILE}
Service status: sudo systemctl status texting
Logs: sudo journalctl -u texting -f

Security note: the dashboard is HTTP and intended for a trusted private LAN only.
Do not port-forward port 8080 or expose it to the public internet.
SUMMARY
