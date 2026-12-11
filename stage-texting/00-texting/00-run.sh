#!/usr/bin/env bash
set -Eeuo pipefail
SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
install -d "${ROOTFS_DIR}/opt/texting/app/static" "${ROOTFS_DIR}/etc/texting" "${ROOTFS_DIR}/var/lib/texting" "${ROOTFS_DIR}/usr/local/lib/texting" "${ROOTFS_DIR}/etc/systemd/system"
cp -a "${SCRIPT_DIR}/files/app/." "${ROOTFS_DIR}/opt/texting/app/"
install -m 0755 "${SCRIPT_DIR}/files/scripts/texting-firstboot.sh" "${ROOTFS_DIR}/usr/local/lib/texting/texting-firstboot.sh"
install -m 0644 "${SCRIPT_DIR}/files/systemd/texting-db-init.service" "${ROOTFS_DIR}/etc/systemd/system/texting-db-init.service"
install -m 0644 "${SCRIPT_DIR}/files/systemd/texting.service" "${ROOTFS_DIR}/etc/systemd/system/texting.service"
on_chroot <<'CHROOT'
set -e
id texting >/dev/null 2>&1 || useradd --system --home-dir /opt/texting --create-home --shell /usr/sbin/nologin texting
chown -R root:texting /opt/texting
chmod 0750 /opt/texting /opt/texting/app
find /opt/texting/app -type d -exec chmod 0750 {} +
find /opt/texting/app -type f -exec chmod 0640 {} +
chmod 0644 /etc/systemd/system/texting-db-init.service /etc/systemd/system/texting.service
chmod 0755 /usr/local/lib/texting/texting-firstboot.sh
chown -R texting:texting /var/lib/texting
python3 -m venv /opt/texting/venv
/opt/texting/venv/bin/pip install --no-cache-dir --upgrade pip
/opt/texting/venv/bin/pip install --no-cache-dir -r /opt/texting/app/requirements.txt
sed -i 's/^PRETTY_NAME=.*/PRETTY_NAME="Texting OS 0.1 (Raspberry Pi)"/' /etc/os-release
printf 'Texting OS 0.1\n' > /etc/issue
printf 'Texting OS 0.1\n' > /etc/issue.net
printf 'texting-os\n' > /etc/hostname
grep -q '^127.0.1.1' /etc/hosts && sed -i 's/^127.0.1.1.*/127.0.1.1\ttexting-os/' /etc/hosts || printf '127.0.1.1\ttexting-os\n' >> /etc/hosts
# NetworkManager manages both Ethernet and onboard Wi-Fi.
install -d /etc/NetworkManager/conf.d
cat > /etc/NetworkManager/conf.d/10-texting-os-wifi.conf <<'NMCONF'
[device]
wifi.scan-rand-mac-address=yes
NMCONF
rfkill unblock wifi || true
systemctl enable NetworkManager.service avahi-daemon.service postgresql.service ufw.service texting-db-init.service texting.service
CHROOT
