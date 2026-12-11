import re
from concurrent.futures import ThreadPoolExecutor

from sqlalchemy import text
import main


def csrf_from(response):
    match = re.search(r'name="csrf_token" value="([^"]+)"', response.text)
    assert match, "CSRF token field missing"
    return match.group(1)


def setup_payload(client, username="owner"):
    page = client.get("/setup")
    return {
        "csrf_token": csrf_from(page),
        "setup_token": "test-one-time-token",
        "username": username,
        "password": "a-unique-password-longer-than-14",
        "confirm": "a-unique-password-longer-than-14",
    }


def test_setup_requires_csrf(client):
    response = client.post("/setup", data={
        "csrf_token": "", "setup_token": "test-one-time-token",
        "username": "owner", "password": "a-unique-password-longer-than-14",
        "confirm": "a-unique-password-longer-than-14",
    })
    assert response.status_code == 403


def test_setup_requires_one_time_token(client):
    payload = setup_payload(client)
    payload["setup_token"] = "wrong-token"
    response = client.post("/setup", data=payload)
    assert response.status_code == 403
    assert not main.admin_exists()


def test_setup_creates_exactly_one_admin_and_consumes_token(client):
    response = client.post("/setup", data=setup_payload(client), follow_redirects=False)
    assert response.status_code == 303
    assert not main.SETUP_TOKEN_FILE.exists()
    with main.engine.connect() as conn:
        assert conn.execute(text("SELECT count(*) FROM admin_account")).scalar_one() == 1


def test_concurrent_setup_cannot_create_two_admins(client):
    clients = []
    payloads = []
    for username in ("owner-one", "owner-two"):
        c = type(client)(client.app)
        clients.append(c)
        payloads.append(setup_payload(c, username))

    def submit(item):
        c, payload = item
        return c.post("/setup", data=payload, follow_redirects=False).status_code

    with ThreadPoolExecutor(max_workers=2) as pool:
        statuses = list(pool.map(submit, zip(clients, payloads)))

    with main.engine.connect() as conn:
        assert conn.execute(text("SELECT count(*) FROM admin_account")).scalar_one() == 1
    assert any(status in (303, 409, 403) for status in statuses)
