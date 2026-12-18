"""ArcFace embeddings via InsightFace on ONNX Runtime (FR-AI-02: load once at startup)."""
from __future__ import annotations

import numpy as np

from .config import Settings
from .detector import DetectedFace, FaceBox, blur_score


class InsightFaceEngine:
    def __init__(self, settings: Settings):
        self._settings = settings
        self._app = None

    @property
    def loaded(self) -> bool:
        return self._app is not None

    @property
    def model_version(self) -> str:
        return self._settings.model_version

    def load(self) -> None:
        from insightface.app import FaceAnalysis  # imported lazily so tests need no model

        s = self._settings
        # Only detection + recognition: skipping landmark/age/gender models is a large speedup.
        app = FaceAnalysis(
            name=s.model_name,
            allowed_modules=["detection", "recognition"],
            providers=["CPUExecutionProvider"],
        )
        app.prepare(ctx_id=-1, det_thresh=s.det_thresh, det_size=(s.det_size, s.det_size))
        app.get(np.zeros((s.det_size, s.det_size, 3), np.uint8))  # warm-up
        self._app = app

    def analyze(self, img: np.ndarray) -> list[DetectedFace]:
        faces = sorted(self._app.get(img), key=lambda f: float(f.det_score), reverse=True)
        height, width = img.shape[:2]
        out: list[DetectedFace] = []
        for f in faces[: self._settings.max_faces]:
            x1, y1, x2, y2 = (int(round(v)) for v in f.bbox)
            x1, y1 = max(x1, 0), max(y1, 0)
            x2, y2 = min(x2, width), min(y2, height)
            w, h = x2 - x1, y2 - y1
            if w <= 0 or h <= 0:
                continue
            out.append(
                DetectedFace(
                    x=x1, y=y1, w=w, h=h,
                    det_score=float(f.det_score),
                    blur=blur_score(img, x1, y1, w, h),
                    embedding=np.asarray(f.normed_embedding, dtype=np.float32),
                )
            )
        out.sort(key=lambda f: f.x)  # stable left-to-right order for the UI
        return out

    def detect_only(self, img: np.ndarray) -> list[FaceBox]:
        """Face boxes without recognition, at the smaller live size. A fraction of the cost of analyze()."""
        size = self._settings.live_det_size
        bboxes, _ = self._app.det_model.detect(img, input_size=(size, size), max_num=0, metric="default")
        height, width = img.shape[:2]
        out: list[FaceBox] = []
        for b in bboxes:
            x1, y1 = max(int(round(b[0])), 0), max(int(round(b[1])), 0)
            x2, y2 = min(int(round(b[2])), width), min(int(round(b[3])), height)
            if x2 - x1 > 0 and y2 - y1 > 0:
                out.append(FaceBox(x1, y1, x2 - x1, y2 - y1, float(b[4])))
        out.sort(key=lambda f: f.x)
        return out[: self._settings.max_faces]
