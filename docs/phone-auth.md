# Phone authentication setup

The API includes a first-stage phone OTP flow at `/api/v1/auth/otp/request` and `/api/v1/auth/otp/verify`.

## Provider configuration

The implementation sends SMS through Twilio Programmable Messaging. Before real SMS can work, configure these values in the protected server environment file `/etc/texting/texting.env` (never commit them):

```ini
TEXTING_TWILIO_ACCOUNT_SID=AC...
TEXTING_TWILIO_AUTH_TOKEN=...
TEXTING_TWILIO_FROM_NUMBER=+1...
TEXTING_OTP_HMAC_SECRET=<long-random-secret>
TEXTING_ADMIN_ALERT_PHONE=+91...
```

Use a Twilio sender number approved for the destination countries and comply with local sender registration and messaging rules. Restrict the environment file to root and the service account. Restart `texting.service` after configuration.

Generate the HMAC secret on the Pi with:

```bash
openssl rand -hex 32
```

Do not paste credentials or generated secrets into GitHub, chat, source code, or screenshots.

## API flow

1. POST `/api/v1/auth/otp/request` with JSON `{"phone_number":"+919876543210"}`.
2. The server generates a six-digit code, stores only an HMAC digest, and sends the code to that phone.
3. The configured administrator number receives a sign-in-request alert, **not the OTP**.
4. POST `/api/v1/auth/otp/verify` with the phone number and six-digit code.
5. A successful response confirms the phone number only. It does not yet create a user account or issue an access token.

Codes expire after five minutes. Resends are limited to one per phone every 60 seconds, and each code allows at most five attempts.

## Security and production work still required

This is an initial development implementation, not a production-ready public authentication service. Before internet exposure, add HTTPS, IP/device rate limits, abuse monitoring, provider delivery-status handling, automated tests, audit events, account registration, signed short-lived access/refresh tokens, and a reviewed recovery/device-change process. Consider a managed verification provider if operating a custom OTP service becomes too costly or difficult.

The owner alert deliberately does not disclose the OTP. Sharing a login code with an administrator would let that administrator impersonate users and would undermine account security.


## Manual development mode (no SMS)

For a private development server only, set `TEXTING_OTP_MODE=development` and `TEXTING_OTP_HMAC_SECRET` in `/etc/texting/texting.env`. Restart `texting.service` after changing the environment. In this mode the server skips Twilio and includes `development_code` in the response to `/api/v1/auth/otp/request`. Submit that six-digit value to `/api/v1/auth/otp/verify` to exercise the real server-side HMAC, expiry, and attempt checks without sending an SMS.

**Never enable development mode on an internet-facing or production server.** The code is returned to the API caller, so anyone able to call the endpoint can read it. The default mode is `sms`. Keep the API on a trusted private network only.
