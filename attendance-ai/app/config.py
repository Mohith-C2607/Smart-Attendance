"""Runtime configuration, read once from environment variables (SRS 3.3)."""
from __future__ import annotations

import os
from dataclasses import dataclass


def _float(name: str, default: float) -> float:
    return float(os.getenv(name, default))


def _int(name: str, default: int) -> int:
    return int(os.getenv(name, default))


@dataclass(frozen=True)
class Settings:
    internal_key: str
    match_threshold: float = 0.40          # NFR-ACC-03
    review_threshold: float = 0.28         # scores in [review, match) become a suggestion for Teacher review
    model_name: str = "buffalo_l"          # buffalo_s is ~5x faster, slightly less accurate
    live_det_size: int = 800               # detect-only size for the 1 s live boxes (smaller = faster)
    det_size: int = 1024                   # detector input; larger finds smaller back-row faces
    det_thresh: float = 0.5
    min_face_px: int = 80                  # FR-ENR-03
    blur_min: float = 40.0                 # Laplacian variance on a 112x112 face crop
    consistency_min: float = 0.25          # minimum pairwise similarity between enrollment images
    max_image_bytes: int = 10 * 1024 * 1024
    max_image_pixels: int = 50_000_000     # decompression-bomb guard
    max_image_side: int = 3000
    max_faces: int = 100
    max_candidates: int = 500
    max_concurrent: int = 2                # parallel model runs; protects CPU
    enroll_min_images: int = 3             # FR-ENR-01
    enroll_max_images: int = 5

    @classmethod
    def from_env(cls) -> "Settings":
        key = os.getenv("AI_INTERNAL_KEY", "").strip()
        if len(key) < 16:
            raise RuntimeError("AI_INTERNAL_KEY must be set to a value of at least 16 characters.")
        return cls(
            internal_key=key,
            match_threshold=_float("MATCH_THRESHOLD", 0.40),
            review_threshold=_float("REVIEW_THRESHOLD", 0.28),
            model_name=os.getenv("MODEL_NAME", "buffalo_l"),
            det_size=_int("DET_SIZE", 1024),
            live_det_size=_int("LIVE_DET_SIZE", 800),
            det_thresh=_float("DET_THRESH", 0.5),
            min_face_px=_int("MIN_FACE_PX", 80),
            blur_min=_float("BLUR_MIN", 40.0),
            consistency_min=_float("CONSISTENCY_MIN", 0.25),
            max_concurrent=_int("MAX_CONCURRENT", 2),
        )

    @property
    def model_version(self) -> str:
        return f"insightface-{self.model_name}"
