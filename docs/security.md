# Security status and operating guidance

## v0.1 boundary

This is a development-only LAN appliance foundation. The dashboard uses HTTP, the first-run flow has no production-grade CSRF/rate-limit controls, and there is no public TLS/reverse-proxy setup. Do not port-forward TCP 8080, expose the dashboard to the internet, or store sensitive/production conversations on this build.

## Credentials

The image build generates a Linux maintenance password and writes it to `deploy/TEXTING-OS-CREDENTIALS.txt` on the build machine. Protect this file and change the password after first boot. Device-specific database and session secrets are generated on first boot and stored in `/etc/texting/texting.env` with restricted permissions.

Never commit credentials, private keys, database dumps or real user data. GitHub Actions artifacts should contain only the image and checksum, not local credential files.

## Before internet deployment

Required work includes HTTPS with certificate renewal, secure session/cookie settings, CSRF protection, login throttling, audit logging, firewall review, SSH key-only maintenance, automated encrypted backups with restore drills, security updates, threat modelling, dependency scanning and penetration testing. Messaging additionally requires a reviewed end-to-end encryption design and key verification model.
