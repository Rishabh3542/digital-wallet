"""Exercise the running Compose service with disposable, randomly named demo accounts."""
import http.cookiejar
import http.client
import json
import secrets
import time
import uuid
from concurrent.futures import ThreadPoolExecutor
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import build_opener, HTTPCookieProcessor, Request

BASE = "http://127.0.0.1:8080/api/"


class Client:
    def __init__(self, name):
        self.name = name
        self.http = build_opener(HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def call(self, route, body=None, headers=None, csrf=True):
        headers = dict(headers or {})
        data = None
        if body is not None:
            if csrf:
                token = self.call("csrf")[1]
                headers[token["header"]] = token["token"]
            if route == "login":
                data = urlencode(body).encode()
                headers["Content-Type"] = "application/x-www-form-urlencoded"
            else:
                data = json.dumps(body).encode()
                headers["Content-Type"] = "application/json"
        try:
            result = self.http.open(Request(BASE + route, data, headers), timeout=15)
        except HTTPError as error:
            result = error
        with result:
            raw = result.read()
            return result.status, json.loads(raw) if raw and "json" in result.headers.get("Content-Type", "") else {}

    def login(self, password):
        assert self.call("login", dict(username=self.name, password=password))[0] == 204

    def send(self, recipient, amount, key=None, owner=None):
        return self.call("transfers", dict(recipient=recipient, amount=amount),
                         {"Idempotency-Key": str(key or uuid.uuid4()), "X-Wallet": owner or self.name})

    def wallet(self):
        status, body = self.call("wallet")
        assert status == 200
        return body


def main():
    a = Client("a" + secrets.token_hex(5))
    b = Client("b" + secrets.token_hex(5))
    for _ in range(90):
        try:
            if a.call("csrf")[0] == 200:
                break
        except (URLError, OSError, http.client.HTTPException):
            pass
        time.sleep(1)
    else:
        raise RuntimeError("Wallet API unavailable. Check docker compose logs app.")
    assert a.call("wallet")[0] == 401
    password = secrets.token_urlsafe(18)
    assert a.call("register", {}, csrf=False)[0] == 403
    for client in (a, b):
        account = dict(handle=client.name, password=password)
        assert client.call("register", account)[0] == 201
        assert client.call("register", account)[0] == 409
        client.login(password)
        assert client.wallet()["balancePaise"] == 100000
    assert a.send(a.name, "1")[0] == 400
    assert a.send(b.name, "1.001")[0] == 400
    assert a.send(b.name, "1", owner=b.name)[0] == 409
    assert a.send(b.name, "1000.01")[0] == 422
    assert a.send("x" + secrets.token_hex(8), "1")[0] == 404
    other = Client(a.name)
    other.login(password)
    key = uuid.uuid4()
    with ThreadPoolExecutor(2) as pool:
        # Two authenticated sessions retry the same request.
        results = list(pool.map(lambda c: c.send(b.name, "125.50", key), (a, other)))
        assert sorted(r[0] for r in results) == [200, 201], results
        assert results[0][1]["receipt"] == results[1][1]["receipt"]
        assert a.send(b.name, "5", key)[0] == 409
        assert a.wallet()["balancePaise"] == 87450 and b.wallet()["balancePaise"] == 112550
        # Either debit fits separately. Only one can succeed.
        results = list(pool.map(lambda c: c.send(b.name, "700"), (a, other)))
        assert sorted(r[0] for r in results) == [201, 422], results
        results = list(pool.map(lambda t: t[0].send(t[1], "1"), ((a, b.name), (b, a.name))))
        assert all(r[0] == 201 for r in results), results
    assert a.wallet()["balancePaise"] == 17450 and b.wallet()["balancePaise"] == 182550
    for _ in range(7):
        assert b.send(a.name, "0.01")[0] == 201
    first = a.wallet()
    assert first["hasMore"] and len(first["activity"]) == 10
    last = a.call("wallet?before=" + str(first["activity"][-1]["id"]))[1]
    assert len(last["activity"]) == 1 and not last["hasMore"]
    assert first["balancePaise"] + b.wallet()["balancePaise"] == 200000
    assert a.call("logout", {})[0] == 204
    assert a.call("wallet")[0] == 401
    print("HTTP, session, concurrency, replay, balances and history checks passed.")


if __name__ == "__main__":
    main()
