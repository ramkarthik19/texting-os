# Texting OS

**A dedicated, headless operating-system image for the Texting self-hosted messaging project.**

Target hardware: Raspberry Pi 4 Model B (4 GB). Architecture: ARM64. Image pipeline: upstream [Raspberry Pi pi-gen](https://github.com/RPi-Distro/pi-gen).

> **Development status:** v0.1 is an early image-build source foundation. It is not a production messaging server. The image must be built and boot-tested before being called a verified release.

## Goals

- Flash one image and boot directly into Texting OS.
- No desktop environment and no separate Raspberry Pi OS installation step.
- Start the database and Texting administration service automatically.
- Provide a LAN-only administration dashboard.
- Support wired Ethernet and onboard dual-band Wi-Fi through NetworkManager.
- Keep components modular for future Android, API, identity, messaging and integration work.
- Support reproducible local builds and GitHub Actions builds.

## Repository layout

```text
.github/workflows/       CI validation and manual image build
api/                     Versioned OpenAPI contract
docs/                    Architecture, development and security notes
stage-texting/           Custom pi-gen stage
  files/app/             Admin/backend foundation
  files/scripts/         First-boot initialization
  files/systemd/         Boot services
build.sh                 Build the complete SD-card image
config.example           Example pi-gen configuration
VERSION                  OS source version
```

## Build the bootable image

Use an internet-connected **64-bit Debian/Ubuntu Linux machine**. Allow at least 40 GB free disk space. The build requires root privileges for pi-gen.

```bash
git clone https://github.com/ramkarthik19/texting-os.git
cd texting-os
sudo bash build.sh
```

The script checks out the exact upstream pi-gen commit recorded in `pi-gen.lock`, adds the native-layout Texting OS stage and writes the compressed image into `deploy/`. It writes a SHA-256 checksum and build manifest beside each image. It does not generate or publish a default Linux password.

## First boot and administrator setup

1. Flash the `.img.xz` image using Raspberry Pi Imager → **Choose OS → Use custom**.
2. Insert the microSD card, connect a monitor and keyboard, connect Ethernet if available, and power on the Pi 4.
3. Use Raspberry Pi Imager's OS customisation before writing the card to create a unique Linux username/password and, preferably, install your SSH public key. The Trixie first-boot account flow in this image has not yet been hardware-verified; do not assume an interactive wizard will appear.
4. Wait for first-boot database initialization and the Texting services to finish starting.
5. From a device on the same LAN, open `http://texting-os.local:8080`, or use `http://<raspberry-pi-lan-ip>:8080` if mDNS is unavailable.
6. Read the one-time dashboard setup token from the local console, or use `sudo cat /var/lib/texting/setup.token` over SSH. Enter it at the setup page and create the separate Texting dashboard administrator account. Use a unique password of at least 14 characters. The token is consumed after successful setup.

For Wi-Fi, use `sudo nmtui` from the local console, or see `docs/development.md` for `nmcli` commands. The v0.1 dashboard does not yet include Wi-Fi configuration controls.

## First-run security\n\nDashboard first-run setup requires a one-time per-device token generated during first boot. The token is displayed on the local console and is readable by root over SSH. CSRF tokens are required on dashboard forms; login and setup attempts are throttled per source address in the running application process. These controls are an Alpha hardening step, not a substitute for HTTPS, persistent rate limiting or a full security review.\n\n## GitHub Actions

- **Validate** runs shell syntax, Python compilation and repository layout checks on pushes and pull requests.
- **Build image** is manually triggered and uploads the compressed image, optional bmap file and SHA-256 checksum as a workflow artifact.
- Do not publish a release image until the build succeeds and it has been boot-tested on actual Raspberry Pi 4 hardware.

## Integration contract

The initial API contract is in [api/openapi.yaml](api/openapi.yaml). It currently covers health and administrator-only system metrics. Android registration, authentication, user-to-user messaging, WebSockets, push notifications and end-to-end encryption are not implemented.

Future public client/server APIs must be versioned under `/api/v1`, documented in OpenAPI and covered by integration tests. Android clients must not couple directly to database tables or internal service implementation.

## Security and limitations

- The dashboard uses HTTP and is intended for a trusted private LAN only. **Do not port-forward port 8080 or expose it to the public internet.**
- SSH is enabled for maintenance. Use the unique Linux account created during first boot; do not reuse the dashboard password.
- No production messaging protocol, public TLS/domain configuration, end-to-end encryption, push notifications or verified backup/restore is included.
- This is an early development foundation. Do not store sensitive or production conversations on it.

See [docs/architecture.md](docs/architecture.md), [docs/development.md](docs/development.md), [docs/integrations.md](docs/integrations.md) and [docs/security.md](docs/security.md).

## License

MIT. See [LICENSE](LICENSE).
