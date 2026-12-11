# Raspberry Pi OS Lite installation and provisioning specification

This document defines the intended installation process. It is a design specification, not yet an executable installer. Do not run commands copied from an unfinished branch on a production machine.

## 1. Prepare the base OS

1. Download the official Raspberry Pi OS Lite (64-bit) image from the Raspberry Pi website.
2. Use Raspberry Pi Imager to write the microSD card.
3. In Imager OS customisation, set a unique Linux owner username and strong password; configure an SSH public key where possible; set hostname to `texting-os`; set locale/timezone; and configure Wi-Fi only if Ethernet will not be used.
4. Prefer Ethernet for first boot and initial provisioning.
5. Boot the Pi and connect using the configured SSH key or local console.
6. Confirm the machine is 64-bit and record the OS release before installing Texting OS.

Do not assume a default `pi` account exists. Do not bake a shared username, password, SSH key or API credential into the project.

## 2. Installer preflight

The future installer must be idempotent and fail closed. Before changing the machine, it must:

- Require root privileges and a supported Raspberry Pi 4 / ARM64 environment.
- Verify Raspberry Pi OS identity and supported Debian release using `/etc/os-release`.
- Check free disk space, memory and network availability.
- Detect whether another Texting OS installation exists and preserve its data.
- Print a plan of changes and require explicit confirmation before package installation or service changes.
- Write a timestamped installation log without recording passwords, tokens or secret values.
- Refuse to run on an unsupported OS, architecture or hardware target.

## 3. Install system dependencies

The installer will use the OS package manager to install only required packages, initially:

- Python 3 and venv support
- PostgreSQL server and client
- build tools only if a dependency requires compilation
- NetworkManager utilities (only if not already present)
- UFW (subject to review of the host's existing firewall)
- curl and CA certificates
- systemd integration

The exact package list must be validated against the selected Raspberry Pi OS release. Do not overwrite an existing network or firewall configuration without showing the change and asking for approval.

## 4. Create service identities and directories

- Create a locked, non-login `texting` system account.
- Install application code under `/opt/texting/releases/<version>`.
- Keep a stable current-version pointer under `/opt/texting/current`.
- Store mutable application data under `/var/lib/texting`.
- Store configuration under `/etc/texting`, owned by root and readable only by the required service group.
- Store logs in journald initially.
- Never make the application code or secrets writable by the web service account.

## 5. Database and application provisioning

- Configure PostgreSQL to listen on localhost only for the initial single-Pi deployment.
- Generate a unique random database password and application signing secret on the device.
- Create a dedicated database role and database; do not use the PostgreSQL superuser from the application.
- Write secrets atomically to a root-owned environment file.
- Install pinned Python dependencies into a dedicated virtual environment.
- Run database migrations as a controlled deployment step before starting the application.
- Enable services only after configuration and database checks pass.

The dashboard administrator is separate from the Linux owner account. Generate a one-time setup token with restrictive permissions, show it only on the local console and make it retrievable by the Linux owner through sudo. Consume it after successful administrator creation.

## 6. Network and first-run access

- Bind the dashboard to the LAN only after firewall policy has been reviewed.
- Do not expose the dashboard to the public internet or recommend router port-forwarding.
- Keep SSH under the Linux owner's control; prefer key-based authentication and test recovery before disabling password authentication.
- Support Wi-Fi configuration through NetworkManager first; dashboard-based Wi-Fi control is a later feature.
- Display the device hostname and local access URL on the console.
- Do not claim HTTPS is enabled until certificates, renewal and secure-cookie behaviour are implemented and tested.

## 7. AI Core provisioning

The AI agent must be a separate systemd service and run without root privileges. It may inspect approved system state and call approved tools. Privileged actions must be delegated to a small local executor with:

- a strict command/action allowlist;
- typed arguments and validation (no concatenated shell command strings);
- owner approval for sensitive changes;
- audit records for requester, action, arguments, result and timestamp;
- timeouts, output limits and rate limits;
- no network-facing root API.

Model-provider credentials, if configured, must be supplied by the owner and stored separately from the ChatGPT app login. The agent must remain useful for local status and diagnostics when the cloud model provider is unavailable.

## 8. Update and rollback lifecycle

The first updater should update application releases only:

1. Fetch signed release metadata from the configured project release source.
2. Verify the signature and artifact digest before installation.
3. Download to a staging directory.
4. Verify compatibility and required free space.
5. Back up database and configuration.
6. Install into a new versioned release directory.
7. Apply migrations with a defined compatibility/rollback policy.
8. Switch the current-version pointer and restart services.
9. Run health checks and a small smoke-test suite.
10. On failure, restore the previous application version and report whether database rollback is safe.

OS package updates remain a separate owner-approved operation in the initial release. Do not combine arbitrary OS upgrades with application OTA.

## 9. Acceptance tests before a first SD-card deployment

- Fresh Raspberry Pi OS Lite install provisions successfully.
- Re-running the installer is safe and does not reset credentials or data.
- Unsupported OS/architecture is rejected without partial installation.
- Application runs as the unprivileged service user.
- PostgreSQL is not exposed on the LAN.
- Dashboard setup token is unique, protected and single-use.
- Firewall does not block the owner's chosen management path.
- Ethernet and Wi-Fi can be configured and survive reboot.
- Services start after reboot and recover from a service crash.
- Application update succeeds; failed update restores the previous release.
- Database and configuration backup can be restored on a clean installation.
- AI Core cannot execute arbitrary root commands and requires approval for sensitive operations.

## 10. Explicitly out of scope for the first installer

- Public remote administration or inbound remote tunnels
- Arbitrary root shell access for the AI model
- Full OS image replacement or A/B root filesystem updates
- Dashboard-managed Wi-Fi changes
- Messaging features not yet implemented (registration, 1:1/group messaging, WebSockets, E2EE and push notifications)
- Production deployment claims before physical Pi 4 testing
