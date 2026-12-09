# Texting OS

**A dedicated, headless operating-system image for the Texting self-hosted messaging project.**

Target hardware: Raspberry Pi 4 Model B (4 GB). Architecture: ARM64. Image pipeline: upstream [Raspberry Pi pi-gen](https://github.com/RPi-Distro/pi-gen).

> **Development status:** v0.1 is an early image-build source foundation. It is not a production messaging server. The image must be built and boot-tested before being called a verified release.

## Goals

- Flash one image and boot directly into Texting OS.
- No desktop environment and no separate Raspberry Pi OS installation step.
- Start the database and Texting administration service automatically.
- Provide a LAN-only administration dashboard.\n- Support wired Ethernet and onboard dual-band Wi-Fi through NetworkManager.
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

The script downloads the upstream pi-gen ARM64 branch, adds the Texting OS stage and writes the compressed image into `deploy/`. It also creates a local maintenance-credentials file; keep that file private.

Flash the resulting `.img.xz` using Raspberry Pi Imager → **Choose OS → Use custom**. Write it to the microSD card, insert it into the Pi 4, connect Ethernet or configure Wi-Fi on first boot, and power on.

On first boot, the Pi initializes its local database credentials and application secret. From a device on the same LAN, open:

- `http://texting-os.local:8080`, or
- `http://<raspberry-pi-lan-ip>:8080` if mDNS is unavailable.

Create the dashboard administrator account. For Wi-Fi, use `sudo nmtui` from a local console, or see `docs/development.md` for `nmcli` commands. The v0.1 dashboard does not yet include Wi-Fi configuration controls.

## GitHub Actions

- **Validate** runs shell syntax, Python compilation and repository layout checks on pushes and pull requests.
- **Build image** is manually triggered and uploads the compressed image as a workflow artifact.
- Do not publish a release image until the build succeeds and it has been boot-tested on actual Raspberry Pi 4 hardware.

## Integration contract

The initial API contract is in [api/openapi.yaml](api/openapi.yaml). It currently covers health and administrator-only system metrics. Android registration, authentication, user-to-user messaging, WebSockets, push notifications and end-to-end encryption are not implemented.

Future public client/server APIs must be versioned under `/api/v1`, documented in OpenAPI and covered by integration tests. Android clients must not couple directly to database tables or internal service implementation.

## Security and limitations

- The dashboard uses HTTP and is intended for a trusted private LAN only. **Do not port-forward port 8080 or expose it to the public internet.**
- SSH is a maintenance interface. Secure it separately and change the generated password after first boot.
- No production messaging protocol, public TLS/domain configuration, end-to-end encryption, push notifications or verified backup/restore is included.
- This is an early development foundation. Do not store sensitive or production conversations on it.

See [docs/architecture.md](docs/architecture.md), [docs/development.md](docs/development.md), [docs/integrations.md](docs/integrations.md) and [docs/security.md](docs/security.md).

## License

MIT. See [LICENSE](LICENSE).
