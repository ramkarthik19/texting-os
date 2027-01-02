# Email authentication setup

The API provides email OTP endpoints at \`/api/v1/auth/otp/request\` and \`/api/v1/auth/otp/verify\`.

## Development mode (no email provider)

For private development only, place these values in \`/etc/texting/texting.env\`:

\`\`\`ini
TEXTING_OTP_MODE=development
TEXTING_OTP_HMAC_SECRET=<long-random-secret>
\`\`\`

Generate a secret on the Pi with \`openssl rand -hex 32\`. Restart \`texting.service\` after changing the environment. In development mode the request endpoint returns \`development_code\`; submit that six-digit value to the verify endpoint. This still exercises server-side HMAC, expiry and attempt checks.

**Never use development mode on an internet-facing or production server.** Anyone who can call the request endpoint can read the code.

## Production email delivery

The current SMTP implementation uses STARTTLS. Configure these values in the protected server environment file:

\`\`\`ini
TEXTING_OTP_MODE=smtp
TEXTING_OTP_HMAC_SECRET=<long-random-secret>
TEXTING_SMTP_HOST=<smtp-host>
TEXTING_SMTP_PORT=587
TEXTING_SMTP_USERNAME=<smtp-username>
TEXTING_SMTP_PASSWORD=<smtp-password>
TEXTING_EMAIL_FROM=<verified-sender-address>
\`\`\`

Use credentials from an email provider or mailbox that permits SMTP sending. Keep the environment file readable only by root and the Texting service account. Never commit credentials or paste them into chat or screenshots.

## API flow

1. POST \`/api/v1/auth/otp/request\` with JSON \`{"email":"person@example.com"}\`.
2. The server generates a six-digit code and stores only its HMAC digest.
3. In SMTP mode, the code is emailed to the address. In development mode, the code is returned in the response for private testing.
4. POST \`/api/v1/auth/otp/verify\` with \`{"email":"person@example.com","code":"123456"}\`.
5. A successful response confirms the email address only. It does not yet create a user account or issue an access token.

Codes expire after five minutes. Resends are limited to one per email every 60 seconds, and each code allows at most five attempts.

## Remaining production work

Before public internet exposure, add HTTPS, IP/device rate limits, abuse monitoring, provider delivery-status handling, automated tests, audit events, account registration, signed short-lived access/refresh tokens, and a reviewed recovery process. The Android screen is being changed to email wording, but its network calls and session handling are still a separate integration step.
