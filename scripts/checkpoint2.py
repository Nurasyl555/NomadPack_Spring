"""Run the checkpoint through a running Gateway using Python's standard library."""
import json
import os
import secrets
import time
import uuid
from urllib.error import HTTPError
from urllib.request import Request, urlopen

base = os.environ.get("GATEWAY_URL", "http://127.0.0.1:8080")
correlation = str(uuid.uuid4())


def request(path, expected, *, body=None, token=None):
    headers = {"Content-Type": "application/json", "X-Correlation-Id": correlation}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = json.dumps(body).encode() if body is not None else None
    try:
        response = urlopen(Request(base + path, data=data, headers=headers), timeout=15)
    except HTTPError as error:
        response = error
    with response:
        if response.status != expected:
            raise RuntimeError(f"{path}: expected {expected}, received {response.status}")
        if response.headers.get("X-Correlation-Id") != correlation:
            raise RuntimeError("Gateway did not return correlation ID")
        return json.loads(response.read() or b"null")


credentials = {"email": f"demo-{uuid.uuid4()}@example.test", "password": secrets.token_urlsafe(20)}
request("/api/v1/gear/1", 401)
request("/api/v1/gear/1", 401, token="invalid")
user = request("/api/auth/register", 201, body=credentials)
token = request("/api/v1/auth/login", 200, body=credentials)["accessToken"]
new_login = request("/api/auth/login", 200, body=credentials)["accessToken"]
request("/api/users/me", 401)
request("/api/admin/checkpoint", 403, token=new_login)
gear = request("/api/v1/gear/1", 200, token=token)
assert gear["id"] == 1
event = request("/api/v1/expeditions/checkpoint-events", 202, body={}, token=token)
assert event["correlationId"] == correlation and event["userId"] == user["id"]
path = "/api/v1/rentals/checkpoint-events/" + event["id"]
for attempt in range(30):
    try:
        receipt = request(path, 200, token=token)
        break
    except RuntimeError as error:
        if "received 404" not in str(error) or attempt == 29:
            raise
        time.sleep(1)
assert receipt == event
print("PASS: JWT, gear lookup, Kafka delivery and persisted receipt", event["id"])
