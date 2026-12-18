import json

import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.detector import DetectedFace
from app.main import create_app
from app.matcher import EMBEDDING_DIM

KEY = {"X-Internal-Key": "test-internal-key-123456"}
rng = np.random.default_rng(3)


def unit():
    v = rng.normal(size=EMBEDDING_DIM).astype(np.float32)
    return v / np.linalg.norm(v)


def face(emb, x=10, size=120, blur=200.0, score=0.99):
    return DetectedFace(x=x, y=10, w=size, h=size, det_score=score, blur=blur, embedding=emb)


class FakeEngine:
    """Returns queued face lists, one list per analyze() call."""
    loaded = True
    model_version = "insightface-fake"

    def __init__(self):
        self.queue = []

    def analyze(self, img):
        return self.queue.pop(0)

    def detect_only(self, img):
        from app.detector import FaceBox
        return [FaceBox(5, 6, 50, 60, 0.97)]


def jpeg(w=200, h=160):
    ok, buf = cv2.imencode(".jpg", np.full((h, w, 3), 128, np.uint8))
    assert ok
    return buf.tobytes()


@pytest.fixture
def engine():
    return FakeEngine()


@pytest.fixture
def client(engine):
    return TestClient(create_app(engine=engine, settings=Settings.from_env()), raise_server_exceptions=False)


def files(n):
    return [("images", (f"{i}.jpg", jpeg(), "image/jpeg")) for i in range(n)]


def test_health_needs_no_key(client):
    r = client.get("/health")
    assert r.status_code == 200 and r.json() == {"status": "ok", "modelVersion": "insightface-fake"}


def test_key_required(client):
    assert client.post("/recognize", files={"image": ("a.jpg", jpeg(), "image/jpeg")}).status_code == 401
    r = client.post("/recognize", headers={"X-Internal-Key": "wrong"}, files={"image": ("a.jpg", jpeg(), "image/jpeg")})
    assert r.status_code == 401 and r.json()["error"] == "UNAUTHORIZED"


def test_recognize_matches_and_marks_unknown(client, engine):
    a, b, stranger = unit(), unit(), unit()
    engine.queue.append([face(a, x=10), face(stranger, x=200)])
    cands = [{"studentId": 1, "template": a.tolist()}, {"studentId": 2, "template": b.tolist()}]
    r = client.post("/recognize", headers=KEY, files={"image": ("a.jpg", jpeg(), "image/jpeg")},
                    data={"candidates": json.dumps(cands), "threshold": "0.4"})
    assert r.status_code == 200
    body = r.json()
    assert body["imageWidth"] == 200 and body["imageHeight"] == 160
    f0, f1 = body["faces"]
    assert f0["matched"] and f0["studentId"] == 1
    assert not f1["matched"] and f1["studentId"] is None


def test_recognize_flags_same_student_twice(client, engine):
    a = unit()
    engine.queue.append([face(a, x=10), face(a, x=200)])
    r = client.post("/recognize", headers=KEY, files={"image": ("a.jpg", jpeg(), "image/jpeg")},
                    data={"candidates": json.dumps([{"studentId": 5, "template": a.tolist()}])})
    faces = r.json()["faces"]
    assert all(f["flagged"] and not f["matched"] and f["studentId"] == 5 for f in faces)


def test_recognize_rejects_bad_candidates_without_echoing_input(client):
    bad = [{"studentId": 1, "template": [0.123456] * 10}]
    r = client.post("/recognize", headers=KEY, files={"image": ("a.jpg", jpeg(), "image/jpeg")},
                    data={"candidates": json.dumps(bad)})
    assert r.status_code == 422 and r.json()["error"] == "INVALID_REQUEST"
    assert "0.123456" not in r.text


def test_recognize_invalid_image(client):
    r = client.post("/recognize", headers=KEY, files={"image": ("a.jpg", b"not an image", "image/jpeg")})
    assert r.status_code == 422 and r.json()["error"] == "INVALID_IMAGE"


def test_enroll_returns_normalized_template(client, engine):
    base = unit()
    for _ in range(3):
        engine.queue.append([face(base + 0.02 * unit())])
    r = client.post("/enroll", headers=KEY, files=files(3))
    assert r.status_code == 200
    body = r.json()
    assert len(body["template"]) == EMBEDDING_DIM
    assert abs(np.linalg.norm(body["template"]) - 1.0) < 1e-4
    assert len(body["quality"]) == 3 and body["modelVersion"] == "insightface-fake"


def test_enroll_reports_duplicate_student(client, engine):
    base = unit()
    for _ in range(3):
        engine.queue.append([face(base)])
    cands = [{"studentId": 42, "template": base.tolist()}, {"studentId": 43, "template": unit().tolist()}]
    r = client.post("/enroll", headers=KEY, files=files(3), data={"candidates": json.dumps(cands)})
    assert [d["studentId"] for d in r.json()["duplicates"]] == [42]


@pytest.mark.parametrize("faces_per_call,code", [
    ([], "NO_FACE"),
    ([face(unit()), face(unit(), x=300)], "MULTIPLE_FACES"),
    ([face(unit(), size=40)], "FACE_TOO_SMALL"),
    ([face(unit(), blur=5.0)], "IMAGE_TOO_BLURRY"),
])
def test_enroll_quality_rejections(client, engine, faces_per_call, code):
    engine.queue.append(faces_per_call)
    r = client.post("/enroll", headers=KEY, files=files(3))
    assert r.status_code == 422
    assert r.json()["error"] == code and r.json()["imageIndex"] == 0


def test_enroll_rejects_mixed_people(client, engine):
    for _ in range(3):
        engine.queue.append([face(unit())])
    r = client.post("/enroll", headers=KEY, files=files(3))
    assert r.json()["error"] == "INCONSISTENT_IMAGES"


def test_enroll_image_count(client):
    r = client.post("/enroll", headers=KEY, files=files(2))
    assert r.status_code == 422 and r.json()["error"] == "INVALID_REQUEST"


def test_recognize_flags_low_confidence_for_review(client, engine):
    a = unit()
    b = unit(); o = b - (b @ a) * a; o /= np.linalg.norm(o)
    weak = (0.33 * a + np.sqrt(1 - 0.33 ** 2) * o).astype(np.float32)
    engine.queue.append([face(weak)])
    r = client.post("/recognize", headers=KEY, files={"image": ("a.jpg", jpeg(), "image/jpeg")},
                    data={"candidates": json.dumps([{"studentId": 3, "template": a.tolist()}])})
    f = r.json()["faces"][0]
    assert (f["studentId"], f["matched"], f["flagged"], f["flagReason"]) == (3, False, True, "LOW_CONFIDENCE")


def test_detect_returns_boxes_without_recognition(client):
    r = client.post("/detect", headers=KEY, files={"image": ("a.jpg", jpeg(), "image/jpeg")})
    assert r.status_code == 200
    body = r.json()
    assert body["faces"] == [{"box": {"x": 5, "y": 6, "w": 50, "h": 60}, "detScore": 0.97}]
    assert body["imageWidth"] == 200 and body["imageHeight"] == 160


def test_detect_needs_key_and_valid_image(client):
    assert client.post("/detect", files={"image": ("a.jpg", jpeg(), "image/jpeg")}).status_code == 401
    r = client.post("/detect", headers=KEY, files={"image": ("a.jpg", b"nope", "image/jpeg")})
    assert r.status_code == 422 and r.json()["error"] == "INVALID_IMAGE"
