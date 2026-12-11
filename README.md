# Texting OS

**A headless server platform for Raspberry Pi 4, built on Raspberry Pi OS Lite (64-bit).**

Texting OS is not a separate Linux distribution at this stage. It is a managed application and server layer installed on a supported Raspberry Pi OS Lite system. This keeps the kernel, firmware, drivers and base OS maintenance with the Raspberry Pi OS project while this repository focuses on the Texting services, dashboard, AI management layer and recovery tooling.

> **Status:** Development foundation. The installer and services require validation on a physical Raspberry Pi 4 before this project can be called a production-ready appliance.

## Supported target

- Raspberry Pi 4 Model B (4 GB target)
- Raspberry Pi OS Lite, 64-bit / ARM64
- Headless operation; no desktop environment
- Ethernet recommended for initial provisioning
- Private LAN access only; no public port forwarding

## What exists today

- FastAPI administration dashboard foundation
- PostgreSQL-backed administrator setup and system metrics
- One-time first-run dashboard setup token
- CSRF protection, session cookies and basic login/setup throttling
- Dedicated unprivileged application service account
- Initial Raspberry Pi OS Lite installer and systemd service definition
- Architecture, provisioning and security documentation

## What is not implemented yet

- User registration, phone-number identity or OTP
- 1:1 or group messaging, WebSockets, delivery receipts or push notifications
- End-to-end encryption
- AI model integration or a privileged AI executor
- Signed OTA release pipeline and tested rollback
- HTTPS/public remote administration
- Verified automated backup and restore
- Physical Raspberry Pi 4 hardware validation

Do not store production conversations or sensitive data on this development build.

## Prepare Raspberry Pi OS Lite

1. Download **Raspberry Pi OS Lite (64-bit)** from the [official Raspberry Pi OS downloads](https://www.raspberrypi.com/software/operating-systems/).
2. Use Raspberry Pi Imager to write the image to a microSD card.
3. In Imager OS customisation, create a unique Linux username and strong password, set hostname to `texting-os`, set locale/timezone, and preferably configure an SSH public key. Configure Wi-Fi here only if Ethernet will not be used.
4. Boot the Pi and connect over Ethernet or the configured Wi-Fi. Confirm SSH/local-console access before installing anything.
5. Clone this repository on the Pi.

Do not assume a default `pi` Linux account exists. Do not put passwords, private keys or API credentials in the repository.

## Install Texting OS

From the repository root:

```bash
sudo bash install.sh
```

The installer checks the OS identity, ARM64 architecture and Raspberry Pi 4 model before making changes. It asks for confirmation when run interactively. For deliberate non-interactive use, set `TEXTING_INSTALL_CONFIRM=yes` in the invoking environment.

It installs PostgreSQL and Python runtime packages, creates a locked `texting` service account, generates device-specific database/session secrets, installs the application into a versioned release directory and configures a systemd service. Re-running it preserves the existing database password, application secret and setup token.

The installer does **not** change Wi-Fi, SSH, firewall rules, router settings or OS unattended-upgrade policy. Review those separately. Keep port 8080 on a trusted private LAN; do not port-forward it.

After installation:

- Dashboard: `http://texting-os.local:8080` or `http://<pi-lan-ip>:8080`
- First-run token: `sudo cat /var/lib/texting/setup.token`
- Service status: `sudo systemctl status texting`
- Logs: `sudo journalctl -u texting -f`

Create the separate dashboard administrator using the one-time token. Use a unique password of at least 14 characters.

## Operations

```bash
sudo systemctl status texting
sudo systemctl restart texting
sudo journalctl -u texting -n 100 --no-pager
curl --fail http://127.0.0.1:8080/api/v1/health
```

PostgreSQL is intended to remain local to the Pi. The web application runs as the unprivileged `texting` user; it must not run as root.

## Security and update policy

- Dashboard HTTP is for a trusted private LAN only.
- Do not expose TCP 8080 to the public internet.
- Keep the Linux maintenance account separate from the dashboard administrator.
- The AI agent, when implemented, must run unprivileged. Sensitive system changes must require explicit owner approval through a narrow, audited executor. No unrestricted model-to-root shell.
- Application updates and base OS package updates will be separate channels.
- Do not call an update system production-ready until signed artifacts, backup/restore and rollback have been tested.

See [architecture decision](docs/architecture-decision-raspberry-pi-os-lite.md), [architecture](docs/architecture.md), [installation and provisioning](docs/installation-and-provisioning.md), [security](docs/security.md) and [development](docs/development.md).

## Development and validation

The GitHub Actions **Validate** workflow checks shell syntax, Python compilation, backend tests and required repository files. It does not install the system on a Raspberry Pi, build a boot image or prove hardware behaviour.

A successful CI run is not a hardware test. Before a release, test fresh installation, repeat installation, reboot, Ethernet/Wi-Fi, dashboard setup, service recovery, backup/restore and update rollback on the actual target Pi 4. Record the tested commit and test results.

## Legacy image builder

The previous custom pi-gen image pipeline and its draft Phase 1 pull request are retained for reference. They are not the primary installation path for this architecture and should not be merged as a substitute for the Lite-based installer.

## License

MIT. See [LICENSE](LICENSE).
