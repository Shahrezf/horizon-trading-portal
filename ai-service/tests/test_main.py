from fastapi.testclient import TestClient

from app.main import app
from app.schemas import DISCLAIMER

client = TestClient(app)


def test_health():
    res = client.get("/health")
    assert res.status_code == 200
    assert res.json()["status"] == "UP"


def test_explain_stub_matches_contract():
    res = client.post(
        "/v1/explain",
        json={"request_id": "req-1", "asset_symbol": "btc", "question": "Why is BTC moving?"},
    )
    assert res.status_code == 200
    body = res.json()
    assert body["contract_version"] == "v1"
    assert body["asset_symbol"] == "BTC"
    assert body["source"] == "stub"
    assert body["disclaimer"] == DISCLAIMER  # NFR-08: every response carries it


def test_explain_rejects_empty_question():
    res = client.post(
        "/v1/explain", json={"request_id": "req-2", "asset_symbol": "BTC", "question": ""}
    )
    assert res.status_code == 422
