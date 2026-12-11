#!/usr/bin/env bash
set -Eeuo pipefail

ENV_FILE=/etc/texting/texting.env
ENV_TMP=/etc/texting/.texting.env.tmp
SETUP_TOKEN_FILE=/var/lib/texting/setup.token
DONE_FILE=/var/lib/texting/firstboot.done
if [[ -f "$DONE_FILE" ]]; then exit 0; fi

install -d -o root -g texting -m 0750 /etc/texting
install -d -o texting -g texting -m 0750 /var/lib/texting

# Generate secrets once. A temporary file plus rename prevents a power loss
# from leaving a truncated environment file that looks valid on next boot.
if [[ -s "$ENV_FILE" ]]; then
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  DB_PASSWORD="${TEXTING_DATABASE_URL#*://texting_app:}"
  DB_PASSWORD="${DB_PASSWORD%@127.0.0.1:*}"
else
  DB_PASSWORD="$(openssl rand -hex 32)"
  APP_SECRET="$(openssl rand -hex 48)"
fi

# Send the password through psql's stdin variable mechanism, not argv where
# it could be exposed in the process list.
if ! runuser -u postgres -- psql -tAc "SELECT 1 FROM pg_roles WHERE rolname='texting_app'" | grep -q 1; then
  runuser -u postgres -- psql -v ON_ERROR_STOP=1 -v db_password="$DB_PASSWORD" <<'SQL'
CREATE ROLE texting_app LOGIN PASSWORD :'db_password';
SQL
else
  runuser -u postgres -- psql -v ON_ERROR_STOP=1 -v db_password="$DB_PASSWORD" <<'SQL'
ALTER ROLE texting_app WITH LOGIN PASSWORD :'db_password';
SQL
fi

if ! runuser -u postgres -- psql -tAc "SELECT 1 FROM pg_database WHERE datname='texting'" | grep -q 1; then
  runuser -u postgres -- createdb --owner=texting_app texting
else
  runuser -u postgres -- psql -v ON_ERROR_STOP=1 -c "ALTER DATABASE texting OWNER TO texting_app"
fi

if [[ ! -s "$ENV_FILE" ]]; then
  umask 077
  cat > "$ENV_TMP" <<ENV
TEXTING_DATABASE_URL=postgresql+psycopg://texting_app:${DB_PASSWORD}@127.0.0.1:5432/texting
TEXTING_SECRET_KEY=${APP_SECRET}
TEXTING_HOST=0.0.0.0
TEXTING_PORT=8080
TEXTING_SETUP_TOKEN_FILE=/var/lib/texting/setup.token
ENV
  chown root:texting "$ENV_TMP"
  chmod 0640 "$ENV_TMP"
  sync "$ENV_TMP"
  mv -f "$ENV_TMP" "$ENV_FILE"
fi

if [[ ! -s "$SETUP_TOKEN_FILE" ]]; then
  SETUP_TOKEN="$(openssl rand -hex 32)"
  TOKEN_TMP="${SETUP_TOKEN_FILE}.tmp"
  umask 077
  printf '%s\n' "$SETUP_TOKEN" > "$TOKEN_TMP"
  chown root:texting "$TOKEN_TMP"
  chmod 0640 "$TOKEN_TMP"
  sync "$TOKEN_TMP"
  mv -f "$TOKEN_TMP" "$SETUP_TOKEN_FILE"
fi

# Re-display an unconsumed token on every boot so an interrupted first boot
# cannot strand a headless owner who has not yet connected over SSH.
if [[ -s "$SETUP_TOKEN_FILE" ]]; then
  SETUP_TOKEN="$(cat "$SETUP_TOKEN_FILE")"
  {
    echo
    echo "Texting OS first-run dashboard setup"
    echo "One-time setup token (also available with: sudo cat $SETUP_TOKEN_FILE):"
    echo "$SETUP_TOKEN"
    echo "Enter this token at http://texting-os.local:8080/setup"
    echo
  } > /dev/console
fi

ufw --force default deny incoming
ufw --force default allow outgoing
for lan in 10.0.0.0/8 172.16.0.0/12 192.168.0.0/16; do
  ufw allow from "$lan" to any port 8080 proto tcp
  ufw allow from "$lan" to any port 22 proto tcp
done
ufw allow from fc00::/7 to any port 8080 proto tcp
ufw allow from fc00::/7 to any port 22 proto tcp
ufw allow from fe80::/10 to any port 8080 proto tcp
ufw allow from fe80::/10 to any port 22 proto tcp
ufw allow 5353/udp
ufw --force enable

touch "$DONE_FILE"
chown texting:texting "$DONE_FILE"
chmod 0640 "$DONE_FILE"
