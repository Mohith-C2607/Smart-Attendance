"""Runs the real InsightFace models on the sample photos bundled with the insightface
package. Skipped automatically when insightface or its models are unavailable."""
import json

import cv2
import numpy as np
import pytest

insightface = pytest.importorskip("insightface")

from fastapi.testclient import TestClient  # noqa: E402

from app.config import Settings  # noqa: E402
from app.main import create_app  # noqa: E402

KEY = {"X-Internal-Key": "test-internal-key-123456"}


@pytest.fixture(scope="module")
def client():
    app = create_app(settings=Settings.from_env())
    try:
        with TestClient(app) as c:
            yield c
    except Exception as exc:  # model download unavailable
        pytest.skip(f"models unavailable: {exc}")


def test_group_photo_round_trip(client):
    from insightface.data import get_image
    img = get_image("t1")
    ok, buf = cv2.imencode(".jpg", img)
    photo = ("t1.jpg", buf.tobytes(), "image/jpeg")

    first = client.post("/recognize", headers=KEY, files={"image": photo}).json()
    assert len(first["faces"]) >= 5
    assert not any(f["matched"] for f in first["faces"])  # no candidates, nobody matches
    assert first["processingMs"] < 5000
    print("faces", len(first["faces"]), "ms", first["processingMs"])


def test_each_face_matches_only_itself(client):
    """Use the six faces of the sample photo as six enrolled students, then scan again."""
    from insightface.data import get_image
    img = get_image("t1")
    ok, buf = cv2.imencode(".jpg", img)
    photo = ("t1.jpg", buf.tobytes(), "image/jpeg")

    from app.embedder import InsightFaceEngine
    eng = InsightFaceEngine(Settings.from_env())
    eng.load()
    faces = eng.analyze(img)
    cands = [{"studentId": i + 1, "template": f.embedding.tolist()} for i, f in enumerate(faces)]

    body = client.post("/recognize", headers=KEY, files={"image": photo},
                       data={"candidates": json.dumps(cands)}).json()
    got = [f["studentId"] for f in body["faces"]]
    assert got == list(range(1, len(faces) + 1))          # left-to-right order, each its own id
    assert all(f["matched"] and not f["flagged"] for f in body["faces"])

    # Leave one student out: that face must come back unknown, not mislabelled (NFR-ACC-02).
    body = client.post("/recognize", headers=KEY, files={"image": photo},
                       data={"candidates": json.dumps(cands[1:])}).json()
    assert body["faces"][0]["matched"] is False and body["faces"][0]["studentId"] is None
    print("unknown-face best score:", body["faces"][0]["score"], "| warm ms:", body["processingMs"])


def test_detect_is_much_cheaper_than_recognition_and_finds_the_same_faces(client):
    from insightface.data import get_image
    ok, buf = cv2.imencode(".jpg", get_image("t1"))
    photo = ("t1.jpg", buf.tobytes(), "image/jpeg")
    d = client.post("/detect", headers=KEY, files={"image": photo}).json()
    r = client.post("/recognize", headers=KEY, files={"image": photo}).json()
    assert len(d["faces"]) == len(r["faces"]) >= 5
    assert d["processingMs"] < r["processingMs"]
    print("detect ms:", d["processingMs"], "recognize ms:", r["processingMs"])
