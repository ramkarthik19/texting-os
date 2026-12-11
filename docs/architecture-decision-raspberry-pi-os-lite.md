# Architecture decision: Raspberry Pi OS Lite foundation

- Status: Accepted for the next development phase
- Date: 2026-12-11
- Target: Raspberry Pi 4 Model B, 4 GB RAM, ARM64

## Decision

Use the official **Raspberry Pi OS Lite (64-bit)** image as the supported base operating system. Build Texting OS as a versioned, reproducible server platform installed on top of it.

Do not continue the custom pi-gen image as the primary development and deployment path for now. Keep the existing pi-gen work and Phase 1 pull request as historical/reference work; do not merge or delete them as part of this decision.

## Why

- Raspberry Pi OS Lite is maintained for Raspberry Pi hardware and avoids owning a complete distribution build and release pipeline.
- The project can focus on its application, security, management experience, AI Core and recovery rather than maintaining boot images and hardware integration.
- A clean installer is easier to test repeatedly on a standard base installation.
- The project can still produce a preconfigured flashable image later, after the installer is proven on real hardware.

This is a project trade-off, not a claim that custom images are inherently unreliable.

## Product boundaries

**Base OS owns:** kernel, firmware, boot process, device drivers, networking primitives, package management, systemd and OS security updates.

**Texting OS owns:** application services, dashboard, PostgreSQL configuration, first-run application setup, AI agent, application configuration, application updates and application-level backup/restore.

Texting OS must not fork or replace Debian/Raspberry Pi OS components without a demonstrated need.

## Supported deployment target

- Raspberry Pi 4 Model B, 4 GB RAM
- ARM64 / aarch64
- Raspberry Pi OS Lite 64-bit
- Headless operation; no desktop environment
- Ethernet recommended for initial provisioning; Wi-Fi may be configured with Raspberry Pi Imager or NetworkManager
- Private LAN access only until HTTPS and remote-access security have been designed and tested

The installer must inspect the actual OS release and architecture. It must fail safely on unsupported systems rather than guessing package names or silently proceeding.

## Service and privilege model

- Run the web application as a dedicated unprivileged `texting` service account.
- Keep application secrets in root-owned files readable only by the service group as required.
- Do not run FastAPI/Uvicorn as root.
- The AI Core runs unprivileged by default.
- Privileged operations go through a separate, narrow executor with an explicit allowlist and audit trail.
- Require owner confirmation for package changes, firewall/network changes, service restarts, file writes outside approved workspaces, updates, reboots and destructive actions.
- Never give the model unrestricted root shell access or expose a root command endpoint on the LAN.
- Do not store ChatGPT login cookies or reuse the ChatGPT mobile/web session. Any cloud model integration must use a supported provider interface and separately configured credentials.

## Update and recovery direction

Separate update channels:
1. Texting OS application and agent updates.
2. Base operating-system package updates.
3. Firmware updates, where applicable.

Application updates should use signed release metadata, verify package hashes/signatures, stage a new version, back up required state, restart services, run health checks and retain a known-good version for rollback. Do not implement an updater that blindly executes arbitrary downloaded shell scripts.

OS package updates should initially be owner-initiated and logged. Automatic unattended security updates can be evaluated after reboot/recovery behaviour is validated. Avoid automatic reboots by default.

A verified recovery plan must include database backup, configuration/secrets backup, restore testing and a documented way to recover from a failed application update. Full-root-filesystem A/B updates are not part of the first implementation.

## Consequences

- The current pi-gen build pipeline is no longer the primary deployment route.
- Existing dashboard/authentication/security work should be adapted, not discarded.
- A new installer and first-boot provisioning flow must be developed and tested.
- A future flashable Texting OS image can be generated from a tested Raspberry Pi OS Lite base and installer, but only after the install path is repeatable.
- No claim of hardware compatibility or production readiness is made until tested on the physical Raspberry Pi 4.
