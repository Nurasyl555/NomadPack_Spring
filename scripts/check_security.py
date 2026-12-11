"""Security check against the local Compose stack (Gateway). Creates disposable test accounts.

Admin checks need BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD in the environment
(the same values identity-service was started with); without them admin steps are skipped.
"""
import base64
import json
import os
import secrets
import uuid
from urllib.error import HTTPError
from urllib.request import Request, urlopen

base = os.environ.get("GATEWAY_URL", "http://127.0.0.1:8080")


def call(method, path, status, token=None, body=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = Request(base + path, None if body is None else json.dumps(body).encode(), headers, method=method)
    try:
        response = urlopen(req, timeout=15)
    except HTTPError as error:
        response = error
    with response:
        data = response.read()
        assert response.status == status, (method, path, response.status, data)
        if status >= 400:
            assert response.headers.get_content_type() == "application/problem+json", (path, data)
            assert json.loads(data)["status"] == status
        return json.loads(data) if data else None


def roles_of(token):
    payload = token.split(".")[1]
    payload += "=" * (-len(payload) % 4)
    return json.loads(base64.urlsafe_b64decode(payload))["roles"]


def signup():
    creds = {"email": f"sec-{uuid.uuid4()}@example.test", "password": secrets.token_urlsafe(24)}
    user = call("POST", "/api/v1/auth/register", 201, body=creds)
    token = call("POST", "/api/v1/auth/login", 200, body=creds)["accessToken"]
    return user["id"], creds, token


# --- аутентификация
call("GET", "/api/v1/users/me", 401)
call("GET", "/api/v1/users/me", 401, token="abc.def.ghi")
call("POST", "/api/v1/auth/login", 401, body={"email": "nobody@example.test", "password": "wrong-password-1"})
call("POST", "/api/v1/auth/register", 400, body={"email": "not-an-email", "password": "short"})

hiker_id, hiker_creds, hiker = signup()
other_id, _, other = signup()
call("POST", "/api/v1/auth/register", 409, body=hiker_creds)

# --- забыли пароль: ответ одинаковый для существующего и несуществующего email
call("POST", "/api/v1/auth/forgot-password", 202, body={"email": hiker_creds["email"]})
call("POST", "/api/v1/auth/forgot-password", 202, body={"email": f"nobody-{uuid.uuid4()}@example.test"})
call("POST", "/api/v1/auth/forgot-password", 400, body={"email": "not-an-email"})
call("POST", "/api/v1/auth/reset-password", 400, body={"token": "not-a-real-token", "newPassword": "Password123!"})
call("POST", "/api/v1/auth/login", 401, body={"email": hiker_creds["email"], "password": "wrong-password-1"})
assert roles_of(hiker) == ["ROLE_HIKER"], roles_of(hiker)

# --- профиль и ownership
me = call("GET", "/api/v1/users/me", 200, token=hiker)
assert me["id"] == hiker_id and me["role"] == "ROLE_HIKER" and "passwordHash" not in me
assert call("PUT", "/api/v1/users/me", 200, token=hiker, body={"displayName": "  Tester  "})["displayName"] == "Tester"
call("GET", f"/api/v1/users/{hiker_id}", 200, token=hiker)
call("GET", f"/api/v1/users/{other_id}", 403, token=hiker)

# --- роли
call("GET", "/api/v1/users", 403, token=hiker)
call("PATCH", f"/api/v1/users/{other_id}/role", 403, token=hiker, body={"role": "ROLE_ADMIN"})

email, password = os.environ.get("BOOTSTRAP_ADMIN_EMAIL"), os.environ.get("BOOTSTRAP_ADMIN_PASSWORD")
if email and password:
    admin = call("POST", "/api/v1/auth/login", 200, body={"email": email, "password": password})["accessToken"]
    assert "ROLE_ADMIN" in roles_of(admin)
    page = call("GET", "/api/v1/users?page=0&size=2", 200, token=admin)
    assert len(page["content"]) <= 2 and page["page"]["totalElements"] >= 3
    call("GET", "/api/v1/users?size=1000", 400, token=admin)
    call("GET", f"/api/v1/users/{hiker_id}", 200, token=admin)
    call("PATCH", f"/api/v1/users/{other_id}/role", 400, token=admin, body={"role": "ROLE_GOD"})
    call("PATCH", f"/api/v1/users/{uuid.uuid4()}/role", 404, token=admin, body={"role": "ROLE_GUIDE"})
    call("PATCH", f"/api/v1/users/{other_id}/role", 200, token=admin, body={"role": "ROLE_GUIDE"})
    # новая роль попадает в токен только после повторного входа
    print("admin checks passed")
else:
    print("admin checks skipped (set BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD)")
print("security checks passed")
