import os
import time
import shutil
import secrets
import hmac
import threading
import logging
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path

import bcrypt
import psutil
from fastapi import FastAPI, Request, Form, HTTPException
from fastapi.responses import HTMLResponse, RedirectResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
from sqlalchemy import create_engine, text
from sqlalchemy.exc import IntegrityError
from starlette.middleware.sessions import SessionMiddleware

APP_DIR = Path(__file__).resolve().parent
DATABASE_URL = os.environ["TEXTING_DATABASE_URL"]
SECRET_KEY = os.environ["TEXTING_SECRET_KEY"]
SETUP_TOKEN_FILE = Path(os.environ.get("TEXTING_SETUP_TOKEN_FILE", "/etc/texting/setup.token"))
COOKIE_SECURE = os.environ.get("TEXTING_HTTPS", "false").lower() == "true"
LOGIN_WINDOW_SECONDS = 900
LOGIN_MAX_ATTEMPTS = 5
engine = create_engine(DATABASE_URL, pool_pre_ping=True, pool_size=5, max_overflow=5)
logger = logging.getLogger("texting.audit")
_attempts: dict[str, list[float]] = {}
_attempts_lock = threading.Lock()
_dummy_hash = bcrypt.hashpw(b"not-a-real-password", bcrypt.gensalt(rounds=12))


@asynccontextmanager
async def lifespan(app: FastAPI):
    with engine.begin() as conn:
        conn.execute(text("""CREATE TABLE IF NOT EXISTS admin_account (
            id SERIAL PRIMARY KEY,
            username VARCHAR(80) UNIQUE NOT NULL,
            password_hash TEXT NOT NULL,
            created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
        )"""))
        # A constant-expression unique index guarantees that at most one
        # dashboard administrator can ever be created, including concurrent requests.
        conn.execute(text("CREATE UNIQUE INDEX IF NOT EXISTS one_texting_admin ON admin_account ((true))"))
        conn.execute(text("CREATE TABLE IF NOT EXISTS system_metadata (key VARCHAR(100) PRIMARY KEY, value TEXT NOT NULL)"))
        conn.execute(text("INSERT INTO system_metadata(key,value) VALUES ('schema_version','0.1') ON CONFLICT (key) DO NOTHING"))
    yield
    engine.dispose()


app = FastAPI(title="Texting OS", docs_url=None, redoc_url=None, lifespan=lifespan)
app.add_middleware(
    SessionMiddleware,
    secret_key=SECRET_KEY,
    session_cookie="texting_admin",
    same_site="strict",
    https_only=COOKIE_SECURE,
    max_age=60 * 60 * 8,
)
app.mount("/static", StaticFiles(directory=str(APP_DIR / "static")), name="static")


@app.middleware("http")
async def security_headers(request: Request, call_next):
    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    response.headers["Permissions-Policy"] = "camera=(), microphone=(), geolocation=()"
    response.headers["Content-Security-Policy"] = "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'"
    response.headers["Cache-Control"] = "no-store"
    return response


def csrf_for(request: Request) -> str:
    token = request.session.get("csrf")
    if not token:
        token = secrets.token_urlsafe(32)
        request.session["csrf"] = token
    return token


def check_csrf(request: Request, supplied: str) -> None:
    expected = request.session.get("csrf", "")
    if not expected or not supplied or not hmac.compare_digest(expected, supplied):
        raise HTTPException(status_code=403, detail="Invalid or missing CSRF token")


def client_key(request: Request) -> str:
    return request.client.host if request.client else "unknown"


def check_throttle(key: str) -> None:
    now = time.monotonic()
    with _attempts_lock:
        recent = [t for t in _attempts.get(key, []) if now - t < LOGIN_WINDOW_SECONDS]
        _attempts[key] = recent
        if len(recent) >= LOGIN_MAX_ATTEMPTS:
            raise HTTPException(status_code=429, detail="Too many attempts. Try again later.")


def record_failure(key: str) -> None:
    with _attempts_lock:
        _attempts.setdefault(key, []).append(time.monotonic())


def clear_failures(key: str) -> None:
    with _attempts_lock:
        _attempts.pop(key, None)


def admin_exists() -> bool:
    with engine.connect() as conn:
        return bool(conn.execute(text("SELECT EXISTS(SELECT 1 FROM admin_account)")).scalar())


def setup_token_valid(supplied: str) -> bool:
    try:
        expected = SETUP_TOKEN_FILE.read_text(encoding="utf-8").strip()
    except OSError:
        return False
    return bool(expected and supplied and hmac.compare_digest(expected, supplied.strip()))


def page(title: str, body: str) -> HTMLResponse:
    html = (APP_DIR / "static" / "shell.html").read_text(encoding="utf-8")
    return HTMLResponse(html.replace("{{TITLE}}", title).replace("{{BODY}}", body))


def require_admin(request: Request) -> None:
    if not request.session.get("admin"):
        raise HTTPException(status_code=401, detail="Administrator login required")


@app.get("/", response_class=HTMLResponse)
def home(request: Request):
    if not admin_exists():
        return RedirectResponse("/setup", status_code=303)
    return RedirectResponse("/dashboard" if request.session.get("admin") else "/login", status_code=303)


@app.get("/setup", response_class=HTMLResponse)
def setup_page(request: Request):
    if admin_exists():
        return RedirectResponse("/login", status_code=303)
    csrf = csrf_for(request)
    return page("First-run setup", f"""<section class="panel narrow"><p class="eyebrow">FIRST-RUN SETUP</p><h1>Set up your server</h1><p class="muted">Enter the one-time setup token displayed on the local console or read it using sudo over SSH.</p><form method="post" action="/setup"><input type="hidden" name="csrf_token" value="{csrf}"><label>One-time setup token</label><input name="setup_token" required autocomplete="off"><label>Administrator username</label><input name="username" minlength="3" maxlength="80" required autocomplete="username"><label>Password</label><input name="password" type="password" minlength="14" required autocomplete="new-password"><label>Confirm password</label><input name="confirm" type="password" minlength="14" required autocomplete="new-password"><button class="primary" type="submit">Create administrator</button></form><p class="hint">Use a unique password of at least 14 characters.</p></section>""")


@app.post("/setup")
def setup_submit(
    request: Request,
    csrf_token: str = Form(...),
    setup_token: str = Form(...),
    username: str = Form(...),
    password: str = Form(...),
    confirm: str = Form(...),
):
    check_csrf(request, csrf_token)
    key = "setup:" + client_key(request)
    check_throttle(key)
    if admin_exists():
        raise HTTPException(status_code=409, detail="Administrator already configured")
    if not setup_token_valid(setup_token):
        record_failure(key)
        logger.warning("setup_rejected remote=%s reason=invalid_token", client_key(request))
        raise HTTPException(status_code=403, detail="Invalid setup token")
    username = username.strip()
    if len(username) < 3 or len(username) > 80 or len(password) < 14 or len(password.encode("utf-8")) > 72 or password != confirm:
        record_failure(key)
        raise HTTPException(status_code=400, detail="Username must be 3–80 characters; password must be 14–72 UTF-8 bytes and match")
    hashed = bcrypt.hashpw(password.encode("utf-8"), bcrypt.gensalt(rounds=12)).decode()
    try:
        with engine.begin() as conn:
            conn.execute(text("INSERT INTO admin_account(username,password_hash) VALUES (:u,:p)"), {"u": username, "p": hashed})
    except IntegrityError:
        logger.warning("setup_race_lost remote=%s", client_key(request))
        raise HTTPException(status_code=409, detail="Administrator has already been configured")
    try:
        SETUP_TOKEN_FILE.unlink()
    except FileNotFoundError:
        pass
    clear_failures(key)
    logger.warning("administrator_created username=%s remote=%s", username, client_key(request))
    request.session.clear()
    return RedirectResponse("/login?created=1", status_code=303)


@app.get("/login", response_class=HTMLResponse)
def login_page(request: Request):
    note = '<p class="success">Administrator created. Please sign in.</p>' if request.query_params.get("created") else ""
    csrf = csrf_for(request)
    return page("Administrator sign in", f"""<section class="panel narrow"><p class="eyebrow">TEXTING OS</p><h1>Administrator sign in</h1>{note}<form method="post" action="/login"><input type="hidden" name="csrf_token" value="{csrf}"><label>Username</label><input name="username" required autocomplete="username"><label>Password</label><input name="password" type="password" required autocomplete="current-password"><button class="primary" type="submit">Sign in</button></form></section>""")


@app.post("/login")
def login_submit(request: Request, csrf_token: str = Form(...), username: str = Form(...), password: str = Form(...)):
    check_csrf(request, csrf_token)
    key = "login:" + client_key(request)
    check_throttle(key)
    with engine.connect() as conn:
        row = conn.execute(text("SELECT username,password_hash FROM admin_account WHERE username=:u"), {"u": username.strip()}).mappings().first()
    candidate = row["password_hash"].encode() if row else _dummy_hash
    valid = len(password.encode("utf-8")) <= 72 and bcrypt.checkpw(password.encode("utf-8")[:72], candidate)
    if not row or not valid:
        record_failure(key)
        logger.warning("login_failed remote=%s", client_key(request))
        return HTMLResponse("<h2>Sign-in failed</h2><p>Invalid username or password.</p><a href='/login'>Try again</a>", status_code=401)
    clear_failures(key)
    request.session.clear()
    request.session["admin"] = row["username"]
    request.session["csrf"] = secrets.token_urlsafe(32)
    logger.info("login_succeeded username=%s remote=%s", row["username"], client_key(request))
    return RedirectResponse("/dashboard", status_code=303)


@app.post("/logout")
def logout(request: Request, csrf_token: str = Form(...)):
    check_csrf(request, csrf_token)
    username = request.session.get("admin", "unknown")
    request.session.clear()
    logger.info("logout username=%s remote=%s", username, client_key(request))
    return RedirectResponse("/login", status_code=303)


@app.get("/dashboard", response_class=HTMLResponse)
def dashboard(request: Request):
    require_admin(request)
    csrf = csrf_for(request)
    body = f'''<header class="topbar"><div><span class="brand">Texting OS</span><span class="badge">FOUNDATION 0.1.0</span></div><form method="post" action="/logout"><input type="hidden" name="csrf_token" value="{csrf}"><button class="quiet" type="submit">Sign out</button></form></header><main><p class="eyebrow">SERVER OVERVIEW</p><h1>Your server</h1><p class="muted">A quiet, self-hosted foundation for Texting.</p><div class="grid"><article class="metric"><span>Service</span><strong id="service">Checking…</strong><small>Application health</small></article><article class="metric"><span>CPU usage</span><strong id="cpu">—</strong><small>Current system load</small></article><article class="metric"><span>Memory</span><strong id="memory">—</strong><small>RAM in use</small></article><article class="metric"><span>Storage</span><strong id="disk">—</strong><small>Root filesystem</small></article></div><section class="panel"><h2>System information</h2><div class="details"><div><span>Hostname</span><strong id="hostname">—</strong></div><div><span>Uptime</span><strong id="uptime">—</strong></div><div><span>Database</span><strong id="database">—</strong></div><div><span>Version</span><strong>Texting OS foundation 0.1.0</strong></div></div></section><section class="panel"><h2>Development status</h2><p class="muted">User messaging, Android integration, real-time delivery, end-to-end encryption, notifications, public TLS and tested backups are not implemented in this foundation.</p></section><p class="footer-note">Local trusted network only. Do not expose port 8080 to the public internet.</p></main><script src="/static/dashboard.js"></script>'''
    return page("Dashboard", body)


@app.get("/api/v1/health")
def health():
    try:
        with engine.connect() as conn:
            conn.execute(text("SELECT 1"))
        db_ok = True
    except Exception:
        db_ok = False
    return JSONResponse({"status": "ok" if db_ok else "degraded", "database": db_ok, "version": "0.1.0"}, status_code=200 if db_ok else 503)


@app.get("/api/v1/admin/metrics")
def metrics(request: Request):
    require_admin(request)
    vm = psutil.virtual_memory()
    disk = shutil.disk_usage("/")
    try:
        with engine.connect() as conn:
            conn.execute(text("SELECT 1"))
        database = "connected"
    except Exception:
        database = "unavailable"
    return {
        "hostname": os.uname().nodename,
        "cpu_percent": psutil.cpu_percent(interval=0.2),
        "memory_percent": vm.percent,
        "memory_used_gb": round((vm.total - vm.available) / (1024**3), 2),
        "memory_total_gb": round(vm.total / (1024**3), 2),
        "disk_percent": round(disk.used / disk.total * 100, 1),
        "disk_used_gb": round(disk.used / (1024**3), 1),
        "disk_total_gb": round(disk.total / (1024**3), 1),
        "uptime_seconds": int(time.monotonic()),
        "database": database,
        "server_time": datetime.now(timezone.utc).isoformat(),
    }
