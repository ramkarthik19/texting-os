"""Phone OTP endpoints for the Texting OS API.

Configure Twilio credentials and OTP secrets in /etc/texting/texting.env.
Never log or return OTP values. The administrator receives an alert only,
not another copy of a user's authentication code.
"""
import hashlib
import hmac
import os
import re
import secrets
import time
from urllib.parse import urlencode
from urllib.request import Request, urlopen

from fastapi import APIRouter, HTTPException, Request as FastAPIRequest
from pydantic import BaseModel, Field
from sqlalchemy import text

router = APIRouter(prefix="/api/v1/auth", tags=["authentication"])
PHONE_RE = re.compile(r"^\+[1-9]\d{7,14}$")
OTP_TTL_SECONDS = 300
MAX_ATTEMPTS = 5
RESEND_WAIT_SECONDS = 60


class OTPRequest(BaseModel):
    phone_number: str = Field(min_length=9, max_length=16, examples=["+919876543210"])


class OTPVerify(BaseModel):
    phone_number: str
    code: str = Field(pattern=r"^\d{6}$")


def _config(name: str) -> str:
    value = os.getenv(name, "").strip()
    if not value:
        raise HTTPException(status_code=503, detail=f"Authentication service is not configured ({name})")
    return value


def _send_sms(to: str, body: str) -> None:
    account = _config("TEXTING_TWILIO_ACCOUNT_SID")
    token = _config("TEXTING_TWILIO_AUTH_TOKEN")
    sender = _config("TEXTING_TWILIO_FROM_NUMBER")
    payload = urlencode({"To": to, "From": sender, "Body": body}).encode()
    req = Request(
        f"https://api.twilio.com/2010-04-01/Accounts/{account}/Messages.json",
        data=payload,
        headers={"Authorization": "Basic " + __import__("base64").b64encode(f"{account}:{token}".encode()).decode(),
                 "Content-Type": "application/x-www-form-urlencoded"},
        method="POST",
    )
    try:
        with urlopen(req, timeout=12) as response:
            if response.status not in (200, 201):
                raise RuntimeError("SMS provider rejected the request")
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Could not deliver verification SMS") from exc


def build_auth_router(engine):
    @router.post("/otp/request", status_code=202)
    def request_otp(payload: OTPRequest, request: FastAPIRequest):
        phone = payload.phone_number.strip()
        if not PHONE_RE.fullmatch(phone):
            raise HTTPException(status_code=422, detail="Use an international number, for example +919876543210")
        secret = _config("TEXTING_OTP_HMAC_SECRET")
        admin_phone = os.getenv("TEXTING_ADMIN_ALERT_PHONE", "").strip()
        now = int(time.time())
        with engine.begin() as conn:
            conn.execute(text("""
                CREATE TABLE IF NOT EXISTS phone_otp (
                    phone_number VARCHAR(16) PRIMARY KEY,
                    code_digest CHAR(64) NOT NULL,
                    expires_at BIGINT NOT NULL,
                    attempts INTEGER NOT NULL DEFAULT 0,
                    sent_at BIGINT NOT NULL
                )
            """))
            row = conn.execute(text("SELECT sent_at FROM phone_otp WHERE phone_number=:p"), {"p": phone}).first()
            if row and now - row.sent_at < RESEND_WAIT_SECONDS:
                raise HTTPException(status_code=429, detail="Please wait before requesting another code")
            code = f"{secrets.randbelow(1_000_000):06d}"
            digest = hmac.new(secret.encode(), f"{phone}:{code}".encode(), hashlib.sha256).hexdigest()
            conn.execute(text("""
                INSERT INTO phone_otp(phone_number,code_digest,expires_at,attempts,sent_at)
                VALUES (:p,:d,:e,0,:s)
                ON CONFLICT (phone_number) DO UPDATE SET
                  code_digest=EXCLUDED.code_digest, expires_at=EXCLUDED.expires_at,
                  attempts=0, sent_at=EXCLUDED.sent_at
            """), {"p": phone, "d": digest, "e": now + OTP_TTL_SECONDS, "s": now})
        _send_sms(phone, f"Your Texting OS verification code is {code}. It expires in 5 minutes. Do not share it.")
        # Notify the owner that a login was requested, without disclosing the OTP.
        if admin_phone:
            try:
                _send_sms(admin_phone, f"Texting OS: a sign-in verification code was requested for {phone}.")
            except HTTPException:
                # Admin alert failure must not invalidate delivery to the person signing in.
                pass
        return {"status": "code_sent", "expires_in_seconds": OTP_TTL_SECONDS}

    @router.post("/otp/verify")
    def verify_otp(payload: OTPVerify):
        phone = payload.phone_number.strip()
        if not PHONE_RE.fullmatch(phone):
            raise HTTPException(status_code=422, detail="Invalid phone number")
        secret = _config("TEXTING_OTP_HMAC_SECRET")
        now = int(time.time())
        with engine.begin() as conn:
            row = conn.execute(text("""
                SELECT code_digest,expires_at,attempts FROM phone_otp WHERE phone_number=:p FOR UPDATE
            """), {"p": phone}).mappings().first()
            if not row:
                raise HTTPException(status_code=400, detail="Request a new verification code")
            if row["expires_at"] < now or row["attempts"] >= MAX_ATTEMPTS:
                conn.execute(text("DELETE FROM phone_otp WHERE phone_number=:p"), {"p": phone})
                raise HTTPException(status_code=400, detail="Code expired or attempt limit reached")
            candidate = hmac.new(secret.encode(), f"{phone}:{payload.code}".encode(), hashlib.sha256).hexdigest()
            if not hmac.compare_digest(candidate, row["code_digest"]):
                conn.execute(text("UPDATE phone_otp SET attempts=attempts+1 WHERE phone_number=:p"), {"p": phone})
                raise HTTPException(status_code=400, detail="Incorrect verification code")
            conn.execute(text("DELETE FROM phone_otp WHERE phone_number=:p"), {"p": phone})
        # This milestone verifies the phone. A signed access-token/user-registration
        # flow is the next implementation step; do not treat this response as a session.
        return {"status": "phone_verified", "phone_number": phone}

    return router
