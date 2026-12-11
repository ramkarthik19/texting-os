# Security status and operating guidance

## v0.1 boundary

This is a development-only LAN appliance foundation. The dashboard still uses HTTP on the trusted LAN and has no public TLS/reverse-proxy setup. The Alpha branch adds CSRF tokens, per-process login/setup throttling and a one-time first-run setup token. Rate-limit state is not persistent or shared across multiple application workers. Do not port-forward TCP 8080, expose the dashboard to the internet, or store sensitive/production conversations on this build.

## First-boot accounts and secrets

The image does not contain a shared/default Linux password. Raspberry Pi OS Trixie's first-boot console wizard creates the Linux maintenance account and password on the device. The dashboard administrator is a separate account created through the local web setup page using a one-time per-device setup token displayed on the local console. Over SSH, an administrator can retrieve it with `sudo cat /var/lib/texting/setup.token`. The token is removed after successful account creation. Choose unique passwords for these accounts.

Device-specific database and session secrets are generated on first boot and stored in `/etc/texting/texting.env` with restricted permissions. The build artifact contains the image, optional bmap file and SHA-256 checksum only.

Never commit credentials, private keys, database dumps or real user data.

## Before internet deployment

Required work includes HTTPS with certificate renewal, secure session/cookie settings, CSRF protection, login throttling, audit logging, firewall review, SSH key-only maintenance, automated encrypted backups with restore drills, security updates, threat modelling, dependency scanning and penetration testing. Messaging additionally requires a reviewed end-to-end encryption design and key verification model.
