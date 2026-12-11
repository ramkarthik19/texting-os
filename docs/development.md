# Development

## Requirements

- 64-bit Debian or Ubuntu build host with internet access.
- At least 40 GB free disk space recommended.
- Root/sudo access for pi-gen and image filesystem operations.
- Raspberry Pi 4 Model B and a spare microSD card for hardware validation.

## Local validation

```bash
bash -n build.sh stage-texting/01-run.sh stage-texting/files/scripts/texting-firstboot.sh
python3 -m compileall -q stage-texting/files/app
```

## Build image

```bash
sudo bash build.sh
```

The build fetches upstream pi-gen. The output image, optional bmap file and SHA-256 checksum are written to `deploy/`. No generated Linux password is placed in the image artifact.

## First boot

1. Flash the image and connect a monitor and keyboard.
2. Use Raspberry Pi Imager OS customisation to create a unique Linux maintenance user/password and preferably install an SSH public key. The interactive Trixie console-wizard behaviour remains unverified on this custom image.
3. Connect Ethernet, or configure Wi-Fi after login.
4. Wait for the database initialization and Texting service to start.
5. Open `http://texting-os.local:8080` from a device on the same trusted LAN. Retrieve the one-time setup token from the local console or with `sudo cat /var/lib/texting/setup.token` over SSH, then create the separate dashboard administrator account.

## Network setup

Use a local console to configure Wi-Fi:

```bash
sudo nmtui
```

Choose **Activate a connection**, select the Wi-Fi network and enter its password. Alternatively:

```bash
nmcli radio wifi on
nmcli device wifi list
sudo nmcli device wifi connect "YOUR_SSID" password "YOUR_WIFI_PASSWORD"
nmcli connection show --active
```

Keep Wi-Fi passwords out of shell history and support logs. Test Ethernet and Wi-Fi independently, then verify routing when both are connected.

## Test checklist\n\nThe setup token is generated once per device and re-displayed on the local console until consumed. The application requires this token for initial administrator creation. The dashboard currently uses HTTP and must remain on a trusted LAN. Login/setup throttling is process-local in this Alpha build.

- Image writes successfully to a supported microSD card.
- Pi 4 boots from the image with Ethernet connected.
- Console first-boot wizard creates a unique Linux maintenance account; no shared default password exists.
- `texting-os.local` resolves on the LAN (or use the device IP).
- First-run dashboard setup creates the admin account once and cannot be repeated after setup.
- Dashboard sign-in and metrics work.
- PostgreSQL and Texting services start after reboot.
- UFW permits access from a private LAN and blocks other inbound traffic.
- Reboot during/after first boot does not rotate credentials or corrupt database initialization.

## Release policy

A successful image build is not proof of a working OS. Mark an image as hardware-verified only after the checklist is run on an actual Pi 4 and the tested commit, image checksum and test notes are recorded.
