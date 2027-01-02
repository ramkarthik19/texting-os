"""Email OTP endpoints for the Texting OS API."""
import hashlib
import hmac
import os
import re
import secrets
import smtplib
import ssl
import time
from email.message import EmailMessage

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel, Field
from sqlalchemy import text

router = APIRouter(prefix="/api/v1/auth", tags=["authentication"])
EMAIL_RE = re.compile(r"^[^\s@]+@[^\s@]+\.[^\s@]+$")
OTP_TTL_SECONDS = 300
MAX_ATTEMPTS = 5
RESEND_WAIT_SECONDS = 60


class OTPRequest(BaseModel):
    email: str = Field(min_length=5, max_length=254, examples=["person@example.com"])


class OTPVerify(BaseModel):
    email: str = Field(min_length=5, max_length=254)
    code: str = Field(pattern=r"^\d{6}$")


def _config(name: str, default: str = "") -> str:
    value = os.getenv(name, default).strip()
    if not value:
        raise HTTPException(status_code=503, detail=f"Authentication service is not configured ({name})")
    return value


def _send_email(to: str, code: str) -> None:
    host = _config("TEXTING_SMTP_HOST")
    port = int(_config("TEXTING_SMTP_PORT", "587"))
    username = _config("TEXTING_SMTP_USERNAME")
    password = _config("TEXTING_SMTP_PASSWORD")
    sender = _config("TEXTING_EMAIL_FROM")
    message = EmailMessage()
    message["Subject"] = "Your Texting OS verification code"
    message["From"] = sender
    message["To"] = to
    message.set_content(f"Your Texting OS verification code is {code}. It expires in 5 minutes. Do not share this code.")
    try:
        with smtplib.SMTP(host, port, timeout=15) as smtp:
            smtp.ehlo()
            smtp.starttls(context=ssl.create_default_context())
            smtp.ehlo()
            smtp.login(username, password)
            smtp.send_message(message)
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Could not deliver verification email") from exc


def build_auth_router(engine):
    @router.post("/otp/request", status_code=202)
    def request_otp(payload: OTPRequest):
        email = payload.email.strip().lower()
        if not EMAIL_RE.fullmatch(email):
            raise HTTPException(status_code=422, detail="Enter a valid email address")
        secret = _config("TEXTING_OTP_HMAC_SECRET")
        dev_mode = os.getenv("TEXTING_OTP_MODE", "smtp").strip().lower() == "development"
        now = int(time.time())
        with engine.begin() as conn:
            row = conn.execute(text("SELECT sent_at FROM email_otp WHERE email=:e"), {"e": email}).first()
            if row and now - row.sent_at < RESEND_WAIT_SECONDS:
                raise HTTPException(status_code=429, detail="Please wait before requesting another code")
            code = f"{secrets.randbelow(1_000_000):06d}"
            digest = hmac.new(secret.encode(), f"{email}:{code}".encode(), hashlib.sha256).hexdigest()
            conn.execute(text("""
                INSERT INTO email_otp(email,code_digest,expires_at,attempts,sent_at)
                VALUES (:e,:d,:x,0,:s)
                ON CONFLICT (email) DO UPDATE SET
                  code_digest=EXCLUDED.code_digest, expires_at=EXCLUDED.expires_at,
                  attempts=0, sent_at=EXCLUDED.sent_at
            """), {"e": email, "d": digest, "x": now + OTP_TTL_SECONDS, "s": now})
        if dev_mode:
            return {"status": "development_code_generated", "expires_in_seconds": OTP_TTL_SECONDS, "development_code": code}
        _send_email(email, code)
        return {"status": "code_sent", "expires_in_seconds": OTP_TTL_SECONDS}

    @router.post("/otp/verify")
    def verify_otp(payload: OTPVerify):
        email = payload.email.strip().lower()
        if not EMAIL_RE.fullmatch(email):
            raise HTTPException(status_code=422, detail="Enter a valid email address")
        secret = _config("TEXTING_OTP_HMAC_SECRET")
        now = int(time.time())
        error = None
        with engine.begin() as conn:
            row = conn.execute(text("""
                SELECT code_digest,expires_at,attempts FROM email_otp WHERE email=:e FOR UPDATE
            """), {"e": email}).mappings().first()
            if not row:
                error = "Request a new verification code"
            elif row["expires_at"] < now or row["attempts"] >= MAX_ATTEMPTS:
                conn.execute(text("DELETE FROM email_otp WHERE email=:e"), {"e": email})
                error = "Code expired or attempt limit reached"
            else:
                candidate = hmac.new(secret.encode(), f"{email}:{payload.code}".encode(), hashlib.sha256).hexdigest()
                if not hmac.compare_digest(candidate, row["code_digest"]):
                    conn.execute(text("UPDATE email_otp SET attempts=attempts+1 WHERE email=:e"), {"e": email})
                    error = "Incorrect verification code"
                else:
                    conn.execute(text("DELETE FROM email_otp WHERE email=:e"), {"e": email})
        if error:
            raise HTTPException(status_code=400, detail=error)
        return {"status": "email_verified", "email": email}

    return router
