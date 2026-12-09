#!/usr/bin/env bash
set -Eeuo pipefail
SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
WORK_DIR="${SCRIPT_DIR}/.work"
PI_GEN_DIR="${WORK_DIR}/pi-gen"
DEPLOY_DIR="${SCRIPT_DIR}/deploy"

if [[ "${EUID}" -ne 0 ]]; then
  echo "Run with: sudo bash build.sh" >&2
  exit 1
fi
case "$SCRIPT_DIR" in *" "*) echo "Build path must not contain spaces." >&2; exit 1;; esac
command -v apt-get >/dev/null || { echo "Use a Debian/Ubuntu 64-bit build host." >&2; exit 1; }

export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y coreutils quilt parted qemu-user-binfmt debootstrap zerofree zip dosfstools e2fsprogs libarchive-tools libcap2-bin grep rsync xz-utils file git curl bc gpg pigz xxd arch-test bmap-tools kmod openssl

mkdir -p "$WORK_DIR" "$DEPLOY_DIR"
if [[ ! -d "$PI_GEN_DIR/.git" ]]; then
  git clone --depth 1 --branch arm64 https://github.com/RPi-Distro/pi-gen.git "$PI_GEN_DIR"
else
  git -C "$PI_GEN_DIR" fetch origin arm64
  git -C "$PI_GEN_DIR" checkout arm64
  git -C "$PI_GEN_DIR" pull --ff-only origin arm64
fi

# pi-gen stages contain numbered sub-stage directories, not scripts at stage root.
rm -rf "$PI_GEN_DIR/stage-texting"
cp -a "$SCRIPT_DIR/stage-texting" "$PI_GEN_DIR/stage-texting"
mkdir -p "$PI_GEN_DIR/stage-texting/00-texting"
mv "$PI_GEN_DIR/stage-texting/files" "$PI_GEN_DIR/stage-texting/00-texting/files"
mv "$PI_GEN_DIR/stage-texting/01-run.sh" "$PI_GEN_DIR/stage-texting/00-texting/00-run.sh"
mv "$PI_GEN_DIR/stage-texting/00-packages" "$PI_GEN_DIR/stage-texting/00-texting/00-packages"
cat > "$PI_GEN_DIR/stage-texting/prerun.sh" <<'PRERUN'
#!/usr/bin/env bash
set -e
if [[ ! -d "${ROOTFS_DIR}" ]]; then
  copy_previous
fi
PRERUN
chmod 0755 "$PI_GEN_DIR/stage-texting/prerun.sh" "$PI_GEN_DIR/stage-texting/00-texting/00-run.sh"

LINUX_PASSWORD="$(openssl rand -hex 18)"
cat > "$PI_GEN_DIR/config" <<CFG
IMG_NAME="Texting-OS-RPi4-v0.1"
PI_GEN_RELEASE="Texting OS 0.1"
RELEASE="trixie"
STAGE_LIST="stage0 stage1 stage2 stage-texting"
DEPLOY_COMPRESSION="xz"
ENABLE_SSH=1
FIRST_USER_NAME="textingadmin"
FIRST_USER_PASS="$LINUX_PASSWORD"
LOCALE_DEFAULT="en_US.UTF-8"
TIMEZONE_DEFAULT="Asia/Kolkata"
KEYBOARD_KEYMAP="us"
KEYBOARD_LAYOUT="English (US)"
WPA_COUNTRY="IN"
CFG
printf 'Texting OS maintenance credentials\nUsername: textingadmin\nPassword: %s\n\nChange this password after first boot. Keep this file private.\n' "$LINUX_PASSWORD" > "$DEPLOY_DIR/TEXTING-OS-CREDENTIALS.txt"
chmod 0600 "$DEPLOY_DIR/TEXTING-OS-CREDENTIALS.txt"
cd "$PI_GEN_DIR"
./build.sh
shopt -s nullglob
# pi-gen prefixes the configured IMG_NAME with the build date.
images=("$PI_GEN_DIR"/deploy/*Texting-OS-RPi4-v0.1*.img.xz "$PI_GEN_DIR"/deploy/*Texting-OS-RPi4-v0.1*.img)
if (( ${#images[@]} == 0 )); then
  echo "No matching image was generated. Contents of pi-gen deploy:" >&2
  find "$PI_GEN_DIR/deploy" -maxdepth 1 -type f -printf '%f\n' >&2 || true
  exit 1
fi
for image in "${images[@]}"; do cp -f "$image" "$DEPLOY_DIR/"; done
cp -f "$PI_GEN_DIR"/deploy/*.bmap "$DEPLOY_DIR/" 2>/dev/null || true
echo "Image build complete: $DEPLOY_DIR"
