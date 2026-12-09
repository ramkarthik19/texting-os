#!/usr/bin/env bash
set -Eeuo pipefail

ENV_FILE=/etc/texting/texting.env
DONE_FILE=/var/lib/texting/firstboot.done
if [[ -f "$DONE_FILE" ]]; then exit 0; fi
install -d -o root -g texting -m 0750 /etc/texting
if [[ -s "$ENV_FILE" ]]; then
  source "$ENV_FILE"
  DB_PASSWORD="${TEXTING_DATABASE_URL#*://texting_app:}"
  DB_PASSWORD="${DB_PASSWORD%@127.0.0.1:*}"
else
  DB_PASSWORD="$(openssl rand -hex 32)"
  APP_SECRET="$(openssl rand -hex 48)"
fi
if ! runuser -u postgres -- psql -tAc "SELECT 1 FROM pg_roles WHERE rolname='texting_app'" | grep -q 1; then
  runuser -u postgres -- psql -v ON_ERROR_STOP=1 -c "CREATE ROLE texting_app LOGIN PASSWORD '${DB_PASSWORD}'"
else
  runuser -u postgres -- psql -v ON_ERROR_STOP=1 -c "ALTER ROLE texting_app WITH LOGIN PASSWORD '${DB_PASSWORD}'"
fi
if ! runuser -u postgres -- psql -tAc "SELECT 1 FROM pg_database WHERE datname='texting'" | grep -q 1; then
  runuser -u postgres -- createdb --owner=texting_app texting
else
  runuser -u postgres -- psql -v ON_ERROR_STOP=1 -c "ALTER DATABASE texting OWNER TO texting_app"
fi
if [[ ! -s "$ENV_FILE" ]]; then
  umask 027
  cat > "$ENV_FILE" <<ENV
TEXTING_DATABASE_URL=postgresql+psycopg://texting_app:${DB_PASSWORD}@127.0.0.1:5432/texting
TEXTING_SECRET_KEY=${APP_SECRET}
TEXTING_HOST=0.0.0.0
TEXTING_PORT=8080
ENV
  chown root:texting "$ENV_FILE"
  chmod 0640 "$ENV_FILE"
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
install -d -o texting -g texting -m 0750 /var/lib/texting
touch "$DONE_FILE"
chown texting:texting "$DONE_FILE"
chmod 0640 "$DONE_FILE"
