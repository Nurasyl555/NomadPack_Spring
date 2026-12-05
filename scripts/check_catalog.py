"""Integration check against the local Compose stack. Creates disposable test accounts."""
import json
import os
import secrets
import subprocess
import uuid
from urllib.error import HTTPError
from urllib.request import Request, urlopen

base = os.environ.get("GATEWAY_URL", "http://127.0.0.1:8080")
gear = "/api/v1/gear"
wardrobe = "/api/v1/wardrobe"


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
            assert response.headers.get_content_type() == "application/problem+json", data
            assert json.loads(data)["status"] == status
        return (json.loads(data) if data else None), response.headers


def account(role="ROLE_HIKER"):
    creds = {"email": f"catalog-{uuid.uuid4()}@example.test", "password": secrets.token_urlsafe(24)}
    user, _ = call("POST", "/api/v1/auth/register", 201, body=creds)
    if role in ("ROLE_GUIDE", "ROLE_ADMIN"):
        # Assign only this freshly registered fixture, through the local database.
        user_id = uuid.UUID(user["id"])
        subprocess.run(["docker", "compose", "exec", "-T", "identity-db", "psql", "-U", "identity",
                        "-d", "identity", "-v", "ON_ERROR_STOP=1", "-c",
                        f"UPDATE account SET role='{role}' WHERE id='{user_id}'"], check=True, stdout=subprocess.DEVNULL)
    login, _ = call("POST", "/api/v1/auth/login", 200, body=creds)
    return login["accessToken"]


def run():
    call("GET", gear, 401)
    call("GET", wardrobe, 401, "invalid")
    hiker, other, guide, admin = account(), account(), account("ROLE_GUIDE"), account("ROLE_ADMIN")
    page, _ = call("GET", gear + "?size=1", 200, hiker)
    assert page["page"]["totalElements"] >= 100 and len(page["content"]) == 1
    path = gear + "?category=TENT&maxWeightGrams=2500&season=EXTREME&waterproofRating=WATERPROOF&minPrice=4150&maxPrice=4200&size=2"
    first, _ = call("GET", path, 200, hiker)
    second, _ = call("GET", path + "&page=1", 200, hiker)
    assert first["page"]["totalElements"] == 3
    results = first["content"] + second["content"]
    assert len({r["id"] for r in results}) == 3
    assert all(r["category"] == "TENT" and r["weightGrams"] <= 2500 and r["season"] == "EXTREME"
               and r["waterproofRating"] == "WATERPROOF" and 4150 <= r["rentalPrice"] <= 4200 for r in results)
    call("GET", gear + "?minPrice=8&maxPrice=2", 400, hiker)
    call("GET", gear + "?size=0", 400, hiker)
    details = dict(name="Тестовая палатка", category="TENT", weightGrams=1200, minTemperatureC=-10,
                   rentalPrice=1700, season="WINTER", waterproofRating="WATERPROOF", volumeLiters=5, wearPercent=10)
    call("POST", gear, 403, hiker, details)
    call("POST", gear, 400, guide, {**details, "wearPercent": 120})
    item, headers = call("POST", gear, 201, guide, details)
    uri = headers["Location"]
    assert uri == f"{gear}/{item['id']}"
    call("PUT", uri, 403, guide, details)
    call("DELETE", uri, 403, guide)
    updated, _ = call("PUT", uri, 200, admin, {**details, "wearPercent": 25})
    assert updated["wearPercent"] == 25
    stored, _ = call("GET", uri, 200, hiker)
    assert stored == updated
    entry, headers = call("POST", wardrobe, 201, hiker, {"gearItemId": item["id"]})
    entry_uri = headers["Location"]
    assert entry in call("GET", wardrobe, 200, hiker)[0]
    assert entry not in call("GET", wardrobe, 200, other)[0]
    call("DELETE", entry_uri, 403, other)
    call("POST", wardrobe, 409, hiker, {"gearItemId": item["id"]})
    call("DELETE", uri, 409, admin)
    call("DELETE", entry_uri, 204, hiker)
    call("DELETE", entry_uri, 404, hiker)
    call("DELETE", uri, 204, admin)
    call("GET", uri, 404, hiker)
    print("PASS: catalog counts, pagination, five filters, role-based CRUD, validation and wardrobe ownership")


if __name__ == "__main__":
    run()
