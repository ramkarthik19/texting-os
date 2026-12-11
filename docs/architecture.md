# Architecture

## Appliance model

Texting OS is a headless ARM64 appliance image for Raspberry Pi 4. The image is generated from Raspberry Pi OS Lite using the upstream pi-gen pipeline plus the repository's `stage-texting` stage. It is not a desktop distribution.

## Boot sequence

1. Linux boots and systemd brings up networking and PostgreSQL.
2. Linux maintenance-account provisioning is not yet hardware-verified for this custom image. The supported initial procedure is to use Raspberry Pi Imager OS customisation to create a unique Linux maintenance account and install an SSH public key; do not assume an interactive first-boot console wizard appears.
3. `texting-db-init.service` runs the idempotent first-boot script.
4. The script creates a dedicated PostgreSQL role/database and generates per-device secrets under `/etc/texting/texting.env`.
5. `texting.service` starts the FastAPI administration foundation and restarts it after unexpected failures.
6. Avahi advertises the hostname for local `.local` discovery.

## Network connectivity

NetworkManager manages both Raspberry Pi 4 Ethernet and onboard 2.4/5 GHz Wi-Fi. Ethernet obtains an address automatically from a DHCP-enabled router. Wi-Fi can be configured from a local console with `nmtui` or with `nmcli` during trusted local maintenance. The image sets the Wi-Fi regulatory country to India (`WPA_COUNTRY=IN`). NetworkManager stores configured credentials in protected system connection profiles. Both interfaces may be present simultaneously; route selection is handled by NetworkManager. The v0.1 dashboard does not yet provide Wi-Fi configuration controls.

## Current services

- PostgreSQL: local database only.
- FastAPI/Uvicorn: local administration web app on TCP 8080.
- NetworkManager and Avahi: network management and local discovery.
- UFW: default-deny inbound policy with private-LAN rules for dashboard and SSH.

## Integration boundaries

The Android app should communicate with a documented, versioned HTTP/WebSocket API. It must not connect to PostgreSQL directly. API authentication, user identities, conversation/message schema, delivery semantics, WebSocket lifecycle and cryptographic protocol are future design work. Do not assume the current dashboard session cookie is a mobile API authentication mechanism.

## Planned service separation

As the messaging system grows, keep these concerns independently testable: identity/authentication, device registration, conversation membership, message submission/delivery, key management, notifications, administration and observability. Avoid introducing distributed infrastructure until a measured need exists on the Pi 4 resource budget.
