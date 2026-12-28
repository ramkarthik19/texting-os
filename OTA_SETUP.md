# OTA update setup

Texting checks the latest GitHub Release for `update.json`, downloads the APK, verifies its SHA-256 digest, and hands it to Android's package installer. Android still displays the installation confirmation; this app cannot silently install updates on a normal consumer phone.

## One-time signing key setup

A release signing key must remain private and must never be regenerated after the first release. Keep a secure offline backup.

On Windows, open PowerShell in a folder you control and run:

```powershell
keytool -genkeypair -v -keystore texting-release.jks -alias texting-release -keyalg RSA -keysize 2048 -validity 10000
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\texting-release.jks")) | Set-Clipboard
```

The second command copies the Base64 keystore contents to the clipboard. Do not commit the keystore or paste its contents into chat.

## Add GitHub repository Actions secrets

In the repository, open **Settings → Secrets and variables → Actions → New repository secret** and add:

- `TEXTING_ANDROID_KEYSTORE_BASE64`: clipboard contents from the command above.
- `TEXTING_ANDROID_STORE_PASSWORD`: keystore password chosen with keytool.
- `TEXTING_ANDROID_KEY_ALIAS`: `texting-release`.
- `TEXTING_ANDROID_KEY_PASSWORD`: key password chosen with keytool.

Do not share these values. Keep the original `texting-release.jks` backed up securely.

## First release / one-time app replacement

The currently installed prototype APK was built with GitHub's temporary runner debug key. A release signed with the permanent key cannot update that install in place. For the first signed release only, uninstall the current prototype and install the signed release APK from the GitHub Release. The current prototype does not store real messages or account data.

After that one-time transition, future releases signed with the same keystore can be installed as normal in-place updates, with Android asking the user to approve each installation.

## Release behavior

A push to `main` that changes app source, Gradle configuration, or this workflow builds a signed release, calculates its SHA-256 digest, and publishes `app-release.apk` plus `update.json` to a GitHub Release. The app's **Check for updates** action reads the latest release manifest.
