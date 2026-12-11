# Architecture

## Appliance model

Texting OS is a headless server platform installed on Raspberry Pi OS Lite (64-bit) for Raspberry Pi 4. The base OS owns the kernel, firmware, drivers, boot process, package management and systemd. This repository owns the application, dashboard, database provisioning, AI management layer and application lifecycle tooling.

The earlier pi-gen image pipeline is retained for reference but is not the primary deployment route.

## Installation and boot sequence

1. The owner provisions Raspberry Pi OS Lite with a unique Linux account, hostname and preferably an SSH public key using Raspberry Pi Imager.
2. The owner clones the repository and runs `sudo bash install.sh`.
3. The installer validates OS identity, architecture and board model before making changes.
4. It installs PostgreSQL and Python runtime packages, creates the locked `texting` service account, generates per-device secrets and installs a versioned application release.
5. systemd starts PostgreSQL and the Texting administration service.
6. The owner retrieves a one-time dashboard setup token with sudo and creates a separate dashboard administrator.

The installer does not configure Wi-Fi, SSH, firewall policy, router settings or unattended OS updates. Those remain owner-controlled until tested management workflows exist.

## Service boundaries

- PostgreSQL: local database; the application connects over loopback.
- FastAPI/Uvicorn: administration web app on TCP 8080, running as the unprivileged `texting` account.
- AI Core (planned): separate unprivileged daemon with local memory and a tool registry.
- Privileged executor (planned): narrow typed operations, explicit owner approval and audit log; never an unrestricted root shell or network-facing root API.

## Network connectivity

Ethernet and Wi-Fi are managed by the installed Raspberry Pi OS networking stack. Ethernet is recommended for initial provisioning. Wi-Fi should be configured through Raspberry Pi Imager or the OS's supported NetworkManager tooling. The installer deliberately does not rewrite network configuration or firewall rules.

The dashboard is HTTP-only at this stage and must remain on a trusted private LAN. Do not port-forward TCP 8080.

## Update and recovery boundaries

Application releases, base OS package updates and firmware updates are separate operations. The initial installer is not an OTA updater. Signed application releases, staged installation, tested rollback, database backup/restore and safe OS update management are future release requirements.

## Messaging integration boundaries

The Android app should communicate with a documented, versioned HTTP/WebSocket API. It must not connect to PostgreSQL directly. API authentication, user identities, conversation/message schema, delivery semantics, WebSocket lifecycle and cryptographic protocol remain future design work. The current dashboard session cookie is not a mobile API authentication mechanism.

Avoid distributed infrastructure until a measured need exists within the Pi 4 resource budget.
