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

The build fetches upstream pi-gen. The output image and a local maintenance credentials file are written to `deploy/`. Never commit or publish the credentials file.

## Test checklist

- Image writes successfully to a supported microSD card.
- Pi 4 boots from the image with Ethernet connected.
- `texting-os.local` resolves on the LAN (or use the device IP).
- First-run setup creates the admin account once and cannot be repeated after setup.
- Dashboard sign-in and metrics work.
- PostgreSQL and Texting services start after reboot.
- UFW permits access from a private LAN and blocks other inbound traffic.
- Reboot during/after first boot does not rotate credentials or corrupt database initialization.

## Release policy

A successful image build is not proof of a working OS. Mark an image as hardware-verified only after the checklist is run on an actual Pi 4 and the tested commit, image checksum and test notes are recorded.
