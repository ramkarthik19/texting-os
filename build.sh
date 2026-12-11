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
# Do not let a previous build's image be mistaken for the output of this run.
rm -f "$DEPLOY_DIR"/*Texting-OS-RPi4-v0.1*.img "$DEPLOY_DIR"/*Texting-OS-RPi4-v0.1*.img.xz "$DEPLOY_DIR"/*Texting-OS-RPi4-v0.1*.bmap "$DEPLOY_DIR"/*Texting-OS-RPi4-v0.1*.sha256
# Pin pi-gen to a reviewed commit so upstream branch movement cannot
# silently change the generated operating system.
source "$SCRIPT_DIR/pi-gen.lock"
if [[ ! "$PI_GEN_COMMIT" =~ ^[0-9a-f]{40}$ ]]; then
  echo "Invalid PI_GEN_COMMIT in pi-gen.lock" >&2
  exit 1
fi
if [[ ! -d "$PI_GEN_DIR/.git" ]]; then
  git init "$PI_GEN_DIR"
  git -C "$PI_GEN_DIR" remote add origin "$PI_GEN_REPOSITORY"
fi
git -C "$PI_GEN_DIR" fetch --depth 1 origin "$PI_GEN_COMMIT"
git -C "$PI_GEN_DIR" checkout --detach FETCH_HEAD
actual_pi_gen_sha="$(git -C "$PI_GEN_DIR" rev-parse HEAD)"
if [[ "$actual_pi_gen_sha" != "$PI_GEN_COMMIT" ]]; then
  echo "pi-gen checkout does not match pi-gen.lock" >&2
  exit 1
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

# Trixie's cloud-init first-boot wizard creates the real maintenance user and
# password on the attached console. Never bake a generated password into an
# image or leave an undistributed credential on the build runner.
cat > "$PI_GEN_DIR/config" <<CFG
IMG_NAME="Texting-OS-RPi4-v0.1"
PI_GEN_RELEASE="Texting OS 0.1"
RELEASE="trixie"
STAGE_LIST="stage0 stage1 stage2 stage-texting"
DEPLOY_COMPRESSION="xz"
ENABLE_SSH=1
ENABLE_CLOUD_INIT=1
FIRST_USER_NAME="pi"
TARGET_HOSTNAME="texting-os"
LOCALE_DEFAULT="en_US.UTF-8"
TIMEZONE_DEFAULT="Asia/Kolkata"
KEYBOARD_KEYMAP="us"
KEYBOARD_LAYOUT="English (US)"
WPA_COUNTRY="IN"
CFG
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
for map in "$PI_GEN_DIR"/deploy/*Texting-OS-RPi4-v0.1*.bmap; do
  [[ -e "$map" ]] && cp -f "$map" "$DEPLOY_DIR/"
done

repo_commit="$(git -C "$SCRIPT_DIR" rev-parse HEAD 2>/dev/null || echo unknown)"
for image in "${images[@]}"; do
  image_name="$(basename "$image")"
  image_path="$DEPLOY_DIR/$image_name"
  image_sha="$(sha256sum "$image_path" | awk '{print $1}')"
  printf '%s  %s\\n' "$image_sha" "$image_name" > "$DEPLOY_DIR/$image_name.sha256"
  cat > "$DEPLOY_DIR/$image_name.build-manifest.json" <<MANIFEST
{
  "product": "Texting OS",
  "version": "0.1.0",
  "architecture": "arm64",
  "target": "Raspberry Pi 4",
  "source_commit": "$repo_commit",
  "pi_gen_commit": "$actual_pi_gen_sha",
  "image_file": "$image_name",
  "image_sha256": "$image_sha",
  "built_at_utc": "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
}
MANIFEST
done
echo "Image build complete: $DEPLOY_DIR"
