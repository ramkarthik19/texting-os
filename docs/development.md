# Development

## Target environment

- Raspberry Pi 4 Model B (4 GB target)
- Raspberry Pi OS Lite (64-bit), ARM64
- Headless; no desktop environment
- Ethernet recommended for initial provisioning
- A spare microSD card and physical Pi 4 are required for hardware validation

## Repository validation

Run the static checks and backend tests on a development machine:

```bash
bash -n install.sh build.sh
python3 -m compileall -q stage-texting/00-texting/files/app tests
python3 -m pip install -r stage-texting/00-texting/files/app/requirements.txt
python3 -m pip install -r requirements-dev.txt
pytest -q
```

GitHub Actions runs the corresponding validation checks. CI does not execute the installer on a Raspberry Pi and does not establish hardware compatibility.

## Install on Raspberry Pi OS Lite

1. Flash the official Raspberry Pi OS Lite (64-bit) image with Raspberry Pi Imager.
2. Use Imager customisation to create a unique Linux user, set hostname to `texting-os`, configure locale/timezone and preferably add an SSH public key.
3. Boot the Pi and verify console/SSH access.
4. Clone this repository and run `sudo bash install.sh`.
5. Retrieve the dashboard setup token with `sudo cat /var/lib/texting/setup.token`.
6. Open `http://texting-os.local:8080` from the same trusted LAN, or use the Pi's LAN IP.
7. Create the separate dashboard administrator account.

The installer currently supports Raspberry Pi OS/Debian identity on ARM64 Raspberry Pi 4 only. It does not configure Wi-Fi, firewall, SSH or router settings. Do not expose the dashboard publicly.

## Useful operations

```bash
sudo systemctl status texting
sudo systemctl restart texting
sudo journalctl -u texting -f
curl --fail http://127.0.0.1:8080/api/v1/health
```

## Hardware acceptance checklist

- [ ] Fresh Raspberry Pi OS Lite installation completes.
- [ ] Installer rejects unsupported OS/architecture/board before changing the machine.
- [ ] First install creates the service account, database, secrets and service.
- [ ] Re-running installer preserves database contents, dashboard admin and secrets.
- [ ] PostgreSQL remains local and application runs as unprivileged `texting`.
- [ ] Setup token is protected and single-use.
- [ ] Ethernet and Wi-Fi operate and survive reboot (configured outside installer).
- [ ] Dashboard and metrics work after reboot.
- [ ] Service restarts after a crash.
- [ ] Backup can be restored on a clean install.
- [ ] A signed application update succeeds and a failed update rolls back.
- [ ] AI Core cannot run arbitrary root commands.

## Release policy

A successful CI run is not proof of a working server. Mark a release hardware-verified only after the checklist is run on an actual Pi 4 and the tested commit, OS image version, test notes and recovery results are recorded.
