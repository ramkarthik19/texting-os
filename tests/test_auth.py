import re
import main


def csrf_from(response):
    match = re.search(r'name="csrf_token" value="([^"]+)"', response.text)
    assert match
    return match.group(1)


def test_login_requires_csrf(client):
    response = client.post("/login", data={"csrf_token": "", "username": "nobody", "password": "wrong"})
    assert response.status_code == 403


def test_failed_logins_are_throttled(client):
    page = client.get("/login")
    token = csrf_from(page)
    for _ in range(main.LOGIN_MAX_ATTEMPTS):
        response = client.post("/login", data={"csrf_token": token, "username": "unknown", "password": "wrong"})
        assert response.status_code == 401
    response = client.post("/login", data={"csrf_token": token, "username": "unknown", "password": "wrong"})
    assert response.status_code == 429
