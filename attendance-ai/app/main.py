"""FastAPI entry point: /enroll, /recognize, /health (FR-AI-01 to FR-AI-06).

Stateless: no database, no files written, no image or embedding ever logged.
"""
from __future__ import annotations

import hmac
import json
import logging
import threading
import time
from contextlib import asynccontextmanager
from typing import Optional

import numpy as np
from fastapi import Depends, FastAPI, File, Form, Header, Request, UploadFile
from fastapi.concurrency import run_in_threadpool
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import TypeAdapter, ValidationError

from .config import Settings
from .detector import decode_image, quality_issue
from .embedder import InsightFaceEngine
from .errors import AiError
from .matcher import EMBEDDING_DIM, find_duplicates, l2_normalize, match_faces
from .schemas import (
    Box, Candidate, DetectedBox, DetectResponse, DuplicateHit, EnrollQuality, EnrollResponse,
    FaceResult, HealthResponse, RecognizeResponse,
)

logger = logging.getLogger("attendance-ai")
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")

_candidates_adapter = TypeAdapter(list[Candidate])


def create_app(engine=None, settings: Optional[Settings] = None) -> FastAPI:
    settings = settings or Settings.from_env()
    owns_engine = engine is None
    engine = engine or InsightFaceEngine(settings)
    gate = threading.BoundedSemaphore(settings.max_concurrent)

    @asynccontextmanager
    async def lifespan(_: FastAPI):
        if owns_engine:
            await run_in_threadpool(engine.load)
            logger.info("model loaded: %s", engine.model_version)
        yield

    # Interactive docs are disabled: this service is internal and key-protected.
    app = FastAPI(title="attendance-ai", version="1.0.0", lifespan=lifespan,
                  docs_url=None, redoc_url=None, openapi_url=None)

    # ---------------------------------------------------------------- errors
    @app.exception_handler(AiError)
    async def _ai_error(_: Request, exc: AiError):
        return JSONResponse(status_code=exc.status,
                            content={"error": exc.code, "message": exc.message, **exc.extra})

    @app.exception_handler(RequestValidationError)
    async def _validation(_: Request, exc: RequestValidationError):
        # Report field names only; never echo input values (NFR-PRV-03).
        fields = sorted({".".join(str(p) for p in e["loc"][1:]) or str(e["loc"][0]) for e in exc.errors()})
        return JSONResponse(status_code=422, content={
            "error": "INVALID_REQUEST", "message": "Invalid or missing fields.", "fields": fields})

    @app.exception_handler(Exception)
    async def _unexpected(_: Request, exc: Exception):
        logger.error("unhandled %s", type(exc).__name__)  # type only, no payload
        return JSONResponse(status_code=500, content={"error": "INTERNAL_ERROR", "message": "Unexpected error."})

    # --------------------------------------------------------------- helpers
    def require_key(x_internal_key: Optional[str] = Header(default=None)) -> None:
        if not x_internal_key or not hmac.compare_digest(
                x_internal_key.encode(), settings.internal_key.encode()):
            raise AiError("UNAUTHORIZED", "Missing or invalid internal key.", 401)

    def read_image(upload: UploadFile) -> np.ndarray:
        data = upload.file.read(settings.max_image_bytes + 1)
        if len(data) > settings.max_image_bytes:
            raise AiError("INVALID_IMAGE", "Image exceeds the 10 MB limit.")
        return decode_image(data, settings)

    def analyze(img: np.ndarray):
        with gate:
            return engine.analyze(img)

    def resolve_threshold(value: Optional[float]) -> float:
        thr = settings.match_threshold if value is None else value
        if not (0.0 < thr <= 1.0):
            raise AiError("INVALID_REQUEST", "threshold must be in (0, 1].")
        return float(thr)

    def parse_candidates(raw: str):
        try:
            items = _candidates_adapter.validate_json(raw or "[]")
        except ValidationError:
            raise AiError("INVALID_REQUEST", "candidates must be a JSON list of {studentId, template}.")
        if len(items) > settings.max_candidates:
            raise AiError("INVALID_REQUEST", f"At most {settings.max_candidates} candidates per request.")
        ids = [c.studentId for c in items]
        if len(set(ids)) != len(ids):
            raise AiError("INVALID_REQUEST", "Duplicate studentId in candidates.")
        if not items:
            return ids, np.zeros((0, EMBEDDING_DIM), np.float32)
        if any(len(c.template) != EMBEDDING_DIM for c in items):
            raise AiError("INVALID_REQUEST", f"Every template must have {EMBEDDING_DIM} values.")
        mat = np.asarray([c.template for c in items], dtype=np.float32)
        if not np.isfinite(mat).all() or (np.linalg.norm(mat, axis=1) < 1e-6).any():
            raise AiError("INVALID_REQUEST", "Templates must be finite, non-zero vectors.")
        return ids, mat

    # ---------------------------------------------------------------- routes
    @app.get("/health", response_model=HealthResponse)
    def health():
        if not engine.loaded:
            return JSONResponse(status_code=503, content={"status": "loading", "modelVersion": engine.model_version})
        return HealthResponse(status="ok", modelVersion=engine.model_version)

    @app.post("/enroll", response_model=EnrollResponse, dependencies=[Depends(require_key)])
    def enroll(
        images: list[UploadFile] = File(...),
        candidates: str = Form("[]"),
        threshold: Optional[float] = Form(None),
    ):
        started = time.perf_counter()
        thr = resolve_threshold(threshold)
        cand_ids, cand_mat = parse_candidates(candidates)
        if not (settings.enroll_min_images <= len(images) <= settings.enroll_max_images):
            raise AiError("INVALID_REQUEST",
                          f"Send {settings.enroll_min_images} to {settings.enroll_max_images} images.")

        embeddings, quality = [], []
        for idx, upload in enumerate(images):
            faces = analyze(read_image(upload))
            if not faces:
                raise AiError("NO_FACE", "No face found.", imageIndex=idx)
            if len(faces) > 1:
                raise AiError("MULTIPLE_FACES", "More than one face found.", imageIndex=idx)
            face = faces[0]
            issue = quality_issue(face, settings)
            if issue:
                raise AiError(issue, "Image quality is too low.", imageIndex=idx)
            embeddings.append(face.embedding)
            quality.append(EnrollQuality(imageIndex=idx, faceSizePx=face.size_px,
                                         blurScore=round(face.blur, 1), detScore=round(face.det_score, 3)))

        embs = l2_normalize(np.vstack(embeddings))
        template = l2_normalize(embs.mean(axis=0))
        # All images must show the same person: every pair must be similar enough.
        sims = embs @ embs.T
        if sims.min() < settings.consistency_min:
            n = len(embs)
            outlier = int(np.argmin((sims.sum(axis=1) - 1.0) / (n - 1)))  # least like the others
            raise AiError("INCONSISTENT_IMAGES", "Images do not appear to show the same person.",
                          imageIndex=outlier)

        dupes = [DuplicateHit(studentId=sid, score=round(score, 4))
                 for sid, score in find_duplicates(template, cand_ids, cand_mat, thr)]
        logger.info("enroll images=%d duplicates=%d ms=%d", len(images), len(dupes),
                    (time.perf_counter() - started) * 1000)
        return EnrollResponse(template=[float(v) for v in template], quality=quality,
                              duplicates=dupes, modelVersion=engine.model_version)

    @app.post("/recognize", response_model=RecognizeResponse, dependencies=[Depends(require_key)])
    def recognize(
        image: UploadFile = File(...),
        candidates: str = Form("[]"),
        threshold: Optional[float] = Form(None),
    ):
        started = time.perf_counter()
        thr = resolve_threshold(threshold)
        cand_ids, cand_mat = parse_candidates(candidates)
        img = read_image(image)
        height, width = img.shape[:2]
        faces = analyze(img)

        if faces:
            review = max(0.05, min(settings.review_threshold, thr - 0.05))
            matches = match_faces(np.vstack([f.embedding for f in faces]), cand_ids, cand_mat, thr, review)
        else:
            matches = []
        results = [
            FaceResult(box=Box(x=f.x, y=f.y, w=f.w, h=f.h), studentId=m.student_id,
                       score=round(m.score, 4), matched=m.matched, flagged=m.flagged,
                       flagReason=m.flag_reason, detScore=round(f.det_score, 3))
            for f, m in zip(faces, matches)
        ]
        elapsed = int((time.perf_counter() - started) * 1000)
        logger.info("recognize faces=%d candidates=%d matched=%d flagged=%d ms=%d",
                    len(results), len(cand_ids), sum(r.matched for r in results),
                    sum(r.flagged for r in results), elapsed)
        return RecognizeResponse(faces=results, imageWidth=width, imageHeight=height, threshold=thr,
                                 modelVersion=engine.model_version, processingMs=elapsed)

    @app.post("/detect", response_model=DetectResponse, dependencies=[Depends(require_key)])
    def detect(image: UploadFile = File(...)):
        """Boxes only, no recognition and no candidates: cheap enough to refresh every second."""
        started = time.perf_counter()
        img = read_image(image)
        height, width = img.shape[:2]
        with gate:
            boxes = engine.detect_only(img)
        return DetectResponse(
            faces=[DetectedBox(box=Box(x=b.x, y=b.y, w=b.w, h=b.h), detScore=round(b.det_score, 3)) for b in boxes],
            imageWidth=width, imageHeight=height, processingMs=int((time.perf_counter() - started) * 1000))

    return app


app = create_app()
