import numpy as np
import pytest
from fastapi.testclient import TestClient

from app import main
from app.embeddings import FOLDER
from tests.test_temperature import weather

client = TestClient(main.app)


def test_prediction_continues_after_the_last_value():
    answer = client.post(
        "/temperature", json={"start": "2022-01-01T06:00:00+06:00", "values": weather(3 * 365).tolist()}
    )
    assert answer.status_code == 200
    body = answer.json()
    assert len(body["hours"]) == 24
    assert body["hours"][0]["time"] == "2024-12-31T00:00:00Z"
    assert body["score"]["model"] < body["score"]["yesterday"]


def test_explains_why_it_cannot_predict():
    answer = client.post("/temperature", json={"start": "2022-01-01T00:00:00Z", "values": [1.0] * 100})
    assert answer.status_code == 422
    assert "Needs 730 days" in answer.json()["detail"]


@pytest.mark.skipif(not (FOLDER / "model.onnx").exists(), reason="run ./download-model.sh first")
def test_similar_meanings_are_close_even_across_languages():
    def embed(kind, *texts):
        answer = client.post("/embed", json={"kind": kind, "texts": texts})
        assert answer.status_code == 200
        return np.array(answer.json()["vectors"])

    passages = embed(
        "passage", "Drink a cup of water every 20 minutes.", "The invoice must be paid by Friday."
    )
    for question in ("How much should workers drink?", "কর্মীদের কতটা পানি পান করা উচিত?"):
        water, invoice = passages @ embed("query", question)[0]
        assert water > invoice + 0.03
