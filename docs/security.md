# Security status and operating guidance

## Current development boundary

Texting OS is an early development server platform. The dashboard uses HTTP and is intended only for a trusted private LAN. Do not port-forward TCP 8080 or expose the dashboard to the public internet. The existing application includes CSRF tokens, per-process login/setup throttling, session cookies and a one-time dashboard setup token. Throttling is in-memory and resets when the application restarts.

The Raspberry Pi OS Linux owner account is created by the owner during Raspberry Pi Imager customisation. The dashboard administrator is a separate account created through the setup page using the device-specific token at `/var/lib/texting/setup.token`. Retrieve it using `sudo cat /var/lib/texting/setup.token`.

## Installer security model

- The installer refuses unsupported OS identities, non-ARM64 systems and non-Pi-4 boards.
- It generates a random database password and application signing secret on the device.
- The database password is stored root-only at `/etc/texting/db-password`; the application environment file is root-owned and group-readable by the service account.
- PostgreSQL is intended to be accessed locally only.
- FastAPI/Uvicorn runs as the locked, unprivileged `texting` account, not root.
- The installer does not change SSH, networking, firewall rules or OS update policy.
- Re-running the installer must preserve secrets and data. If required credential state is missing, it should stop rather than silently rotate credentials.

## AI management security (required before implementation)

The AI agent must run unprivileged. System changes must be represented as typed, allowlisted actions and executed by a small local privileged broker. Require explicit owner approval for package installation/removal, firewall or network changes, service restarts, writes outside approved workspaces, updates, reboots and destructive operations. Record an audit trail. Do not expose a root API on the LAN and never give a model an unrestricted root shell.

Cloud model credentials, if used, must be supplied by the owner and stored separately from ChatGPT app login credentials. The agent should retain basic local diagnostics when the model provider is unavailable.

## Before production or internet deployment

Required work includes HTTPS with certificate renewal, secure cookie settings, persistent rate limiting, username validation and log sanitisation, audit logging, firewall review, SSH key-based maintenance, encrypted backups with restore drills, signed update artifacts, rollback tests, dependency scanning, threat modelling and penetration testing. Messaging additionally requires a reviewed end-to-end encryption design and key verification model.

Never commit credentials, private keys, database dumps or real user data.
