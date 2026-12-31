import os
import time
import shutil
import psutil
import bcrypt
from datetime import datetime, timezone
from pathlib import Path

from fastapi import FastAPI, Request, Form, HTTPException
from fastapi.responses import HTMLResponse, RedirectResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
from starlette.middleware.sessions import SessionMiddleware
from sqlalchemy import create_engine, text
from phone_auth import build_auth_router

APP_DIR = Path(__file__).resolve().parent
DATABASE_URL = os.environ["TEXTING_DATABASE_URL"]
SECRET_KEY = os.environ["TEXTING_SECRET_KEY"]
engine = create_engine(DATABASE_URL, pool_pre_ping=True, pool_size=5, max_overflow=5)
app = FastAPI(title="Texting OS", docs_url=None, redoc_url=None)
app.include_router(build_auth_router(engine))
app.add_middleware(SessionMiddleware, secret_key=SECRET_KEY, session_cookie="texting_admin", same_site="strict", https_only=False, max_age=60 * 60 * 8)
app.mount("/static", StaticFiles(directory=str(APP_DIR / "static")), name="static")


def init_db():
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
        conn.execute(text("CREATE TABLE IF NOT EXISTS admin_account (id SERIAL PRIMARY KEY, username VARCHAR(80) UNIQUE NOT NULL, password_hash TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW())"))
        conn.execute(text("CREATE TABLE IF NOT EXISTS system_metadata (key VARCHAR(100) PRIMARY KEY, value TEXT NOT NULL)"))
        conn.execute(text("INSERT INTO system_metadata(key,value) VALUES ('schema_version','0.1') ON CONFLICT (key) DO NOTHING"))


@app.on_event("startup")
def startup():
    init_db()


def admin_exists():
    with engine.connect() as conn:
        return conn.execute(text("SELECT EXISTS(SELECT 1 FROM admin_account)")).scalar()


def page(title, body):
    html = (APP_DIR / "static" / "shell.html").read_text()
    return HTMLResponse(html.replace("{{TITLE}}", title).replace("{{BODY}}", body))


def require_admin(request: Request):
    if not request.session.get("admin"):
        raise HTTPException(status_code=401, detail="Administrator login required")


@app.get("/", response_class=HTMLResponse)
def home(request: Request):
    if not admin_exists():
        return RedirectResponse("/setup", status_code=303)
    return RedirectResponse("/dashboard" if request.session.get("admin") else "/login", status_code=303)


@app.get("/setup", response_class=HTMLResponse)
def setup_page():
    if admin_exists():
        return RedirectResponse("/login", status_code=303)
    return page("First-run setup", '''<section class="panel narrow"><p class="eyebrow">FIRST-RUN SETUP</p><h1>Set up your server</h1><p class="muted">Create the local administrator account.</p><form method="post" action="/setup"><label>Administrator username</label><input name="username" minlength="3" maxlength="80" required autocomplete="username"><label>Password</label><input name="password" type="password" minlength="14" required autocomplete="new-password"><label>Confirm password</label><input name="confirm" type="password" minlength="14" required autocomplete="new-password"><button class="primary" type="submit">Create administrator</button></form><p class="hint">Use at least 14 characters.</p></section>''')


@app.post("/setup")
def setup_submit(username: str = Form(...), password: str = Form(...), confirm: str = Form(...)):
    if admin_exists():
        raise HTTPException(status_code=409, detail="Administrator already configured")
    username = username.strip()
    if len(username) < 3 or len(username) > 80 or len(password) < 14 or len(password.encode("utf-8")) > 72 or password != confirm:
        raise HTTPException(status_code=400, detail="Username must be 3–80 characters; password must be 14–72 UTF-8 bytes and match")
    hashed = bcrypt.hashpw(password.encode(), bcrypt.gensalt(rounds=12)).decode()
    with engine.begin() as conn:
        conn.execute(text("INSERT INTO admin_account(username,password_hash) VALUES (:u,:p)"), {"u": username, "p": hashed})
    return RedirectResponse("/login?created=1", status_code=303)


@app.get("/login", response_class=HTMLResponse)
def login_page(request: Request):
    note = '<p class="success">Administrator created. Please sign in.</p>' if request.query_params.get("created") else ""
    return page("Administrator sign in", f'''<section class="panel narrow"><p class="eyebrow">TEXTING OS</p><h1>Administrator sign in</h1>{note}<form method="post" action="/login"><label>Username</label><input name="username" required autocomplete="username"><label>Password</label><input name="password" type="password" required autocomplete="current-password"><button class="primary" type="submit">Sign in</button></form></section>''')


@app.post("/login")
def login_submit(request: Request, username: str = Form(...), password: str = Form(...)):
    with engine.connect() as conn:
        row = conn.execute(text("SELECT username,password_hash FROM admin_account WHERE username=:u"), {"u": username.strip()}).mappings().first()
    if not row or len(password.encode("utf-8")) > 72 or not bcrypt.checkpw(password.encode(), row["password_hash"].encode()):
        return HTMLResponse("<h2>Sign-in failed</h2><p>Invalid username or password.</p><a href='/login'>Try again</a>", status_code=401)
    request.session.clear()
    request.session["admin"] = row["username"]
    return RedirectResponse("/dashboard", status_code=303)


@app.post("/logout")
def logout(request: Request):
    request.session.clear()
    return RedirectResponse("/login", status_code=303)


@app.get("/dashboard", response_class=HTMLResponse)
def dashboard(request: Request):
    require_admin(request)
    body = '''<header class="topbar"><div><span class="brand">Texting OS</span><span class="badge">FOUNDATION 0.1</span></div><form method="post" action="/logout"><button class="quiet" type="submit">Sign out</button></form></header><main><p class="eyebrow">SERVER OVERVIEW</p><h1>Your server</h1><p class="muted">A quiet, self-hosted foundation for Texting.</p><div class="grid"><article class="metric"><span>Service</span><strong id="service">Checking…</strong><small>Application health</small></article><article class="metric"><span>CPU usage</span><strong id="cpu">—</strong><small>Current system load</small></article><article class="metric"><span>Memory</span><strong id="memory">—</strong><small>RAM in use</small></article><article class="metric"><span>Storage</span><strong id="disk">—</strong><small>Root filesystem</small></article></div><section class="panel"><h2>System information</h2><div class="details"><div><span>Hostname</span><strong id="hostname">—</strong></div><div><span>Uptime</span><strong id="uptime">—</strong></div><div><span>Database</span><strong id="database">—</strong></div><div><span>Version</span><strong>Texting OS foundation 0.1</strong></div></div></section><section class="panel"><h2>Development status</h2><p class="muted">User messaging, Android integration, real-time delivery, end-to-end encryption, notifications, public TLS and tested backups are not implemented in this foundation.</p></section><p class="footer-note">Local trusted network only. Do not expose port 8080 to the public internet.</p></main><script src="/static/dashboard.js"></script>'''
    return page("Dashboard", body)


@app.get("/api/v1/health")
def health():
    try:
        with engine.connect() as conn:
            conn.execute(text("SELECT 1"))
        db_ok = True
    except Exception:
        db_ok = False
    return JSONResponse({"status": "ok" if db_ok else "degraded", "database": db_ok, "version": "0.1"})


@app.get("/api/v1/admin/metrics")
def metrics(request: Request):
    require_admin(request)
    vm = psutil.virtual_memory()
    disk = shutil.disk_usage("/")
    return {"hostname": os.uname().nodename, "cpu_percent": psutil.cpu_percent(interval=0.2), "memory_percent": vm.percent, "memory_used_gb": round((vm.total-vm.available)/(1024**3),2), "memory_total_gb": round(vm.total/(1024**3),2), "disk_percent": round(disk.used/disk.total*100,1), "disk_used_gb": round(disk.used/(1024**3),1), "disk_total_gb": round(disk.total/(1024**3),1), "uptime_seconds": int(time.monotonic()), "database": "connected", "server_time": datetime.now(timezone.utc).isoformat()}
