"""Два сценария защиты NomadPack. Требуется запущенный Docker Compose."""
import json
import os
import secrets
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

BASE = os.getenv("GATEWAY_URL", "http://127.0.0.1:18080").rstrip("/") + "/api/v1"


def request(path, body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = json.dumps(body).encode() if body is not None else None
    try:
        with urlopen(Request(BASE + path, data, headers), timeout=20) as response:
            return json.load(response)
    except HTTPError as error:
        raise RuntimeError(f"{path}: HTTP {error.code}: {error.read().decode()}") from error


def demonstrate(token, items, budget, trip_status, rental_status):
    trip = request("/expeditions", dict(name="Зимний поход на БАО", destination="БАО",
                   season="WINTER", minTemperatureC=-10, maxWeightGrams=15000, budget=budget), token)
    path = "/expeditions/" + trip["id"]
    print(f"\nПоход {trip['id']}, бюджет {budget}", flush=True)
    for item in items:
        request(path + "/loadout", dict(gearItemId=item["id"], source="RENTAL", quantity=1), token)
        print(f"  {item['name']} · {item['weightGrams']} г · аренда {item['rentalPrice']}")

    def stock():
        result = []
        for item in items:
            data = request("/gear/" + str(item["id"]), token=token)
            print("  ОТВЕТ КАТАЛОГА:", data)  # отладка, потом можно удалить
            result.append(data["availableQuantity"])
        return result

    before = stock()
    request(path + "/confirm", {"paymentToken": "TEST_OK"}, token)
    for _ in range(45):
        status = request(path, token=token)["status"]
        if status != "PENDING_PROVISIONING":
            break
        time.sleep(1)
    if status != trip_status:
        raise RuntimeError(f"Поход: ожидали {trip_status}, получили {status}")
    order = request("/rentals/by-expedition/" + trip["id"], token=token)
    if order["status"] != rental_status or (rental_status == "REJECTED" and order["rejectionReason"] != "INSUFFICIENT_BUDGET"):
        raise RuntimeError(f"Неожиданный результат аренды: {order['status']}, {order['rejectionReason']}")
    print(f"  Заказ: {order['status']} · сумма {order['totalAmount']}")
    if order["rejectionReason"]:
        print("  Причина:", order["rejectionReason"])
    expected = [n - 1 if rental_status == "CONFIRMED" else n for n in before]
    for _ in range(45):
        after = stock()
        if after == expected:
            break
        time.sleep(1)
    if after != expected:
        raise RuntimeError(f"Ожидали остатки {expected}, получили {after}")
    print(f"  Остатки каталога: {before} → {after}")
    print("  Итог похода:", status)


def main():
    credentials = dict(email=f"defence-{secrets.token_hex(8)}@example.test", password=secrets.token_urlsafe(20))
    request("/auth/register", credentials)
    token = request("/auth/login", credentials)["accessToken"]
    items = []
    for category in ("SLEEPING_BAG", "TENT"):
        page = request("/gear?size=100&category=" + category, token=token)
        items.append(next(item for item in page["content"] if item["minTemperatureC"] <= -10))
    demonstrate(token, items, 50000, "READY_FOR_EXPEDITION", "CONFIRMED")
    demonstrate(token, items, 1, "PACKING_FAILED", "REJECTED")


if __name__ == "__main__":
    main()