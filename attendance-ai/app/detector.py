"""Image decoding, face data type and quality checks (FR-ENR-03)."""
from __future__ import annotations

import io
from dataclasses import dataclass
from typing import Optional

import cv2
import numpy as np
from PIL import Image

from .config import Settings
from .errors import AiError

_JPEG = b"\xff\xd8\xff"
_PNG = b"\x89PNG\r\n\x1a\n"


@dataclass
class FaceBox:
    """Detection only (no embedding): used for the fast live box refresh."""
    x: int
    y: int
    w: int
    h: int
    det_score: float


@dataclass
class DetectedFace:
    x: int
    y: int
    w: int
    h: int
    det_score: float
    blur: float
    embedding: np.ndarray  # L2-normalized, 512 floats

    @property
    def size_px(self) -> int:
        return min(self.w, self.h)


def decode_image(data: bytes, settings: Settings) -> np.ndarray:
    """Validate real image type and size, decode to BGR, downscale huge photos."""
    if not data or not (data.startswith(_JPEG) or data.startswith(_PNG)):
        raise AiError("INVALID_IMAGE", "Only JPEG and PNG images are accepted.")
    try:
        with Image.open(io.BytesIO(data)) as probe:  # header-only read
            width, height = probe.size
    except Exception:
        raise AiError("INVALID_IMAGE", "The image could not be read.")
    if width * height > settings.max_image_pixels or min(width, height) < 32:
        raise AiError("INVALID_IMAGE", "Image dimensions are not acceptable.")
    img = cv2.imdecode(np.frombuffer(data, np.uint8), cv2.IMREAD_COLOR)  # applies EXIF rotation
    if img is None:
        raise AiError("INVALID_IMAGE", "The image could not be decoded.")
    longest = max(img.shape[:2])
    if longest > settings.max_image_side:
        scale = settings.max_image_side / longest
        img = cv2.resize(img, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
    return img


def blur_score(img: np.ndarray, x: int, y: int, w: int, h: int) -> float:
    """Variance of the Laplacian on a normalized face crop; higher means sharper."""
    crop = img[max(y, 0): y + h, max(x, 0): x + w]
    if crop.size == 0:
        return 0.0
    gray = cv2.cvtColor(crop, cv2.COLOR_BGR2GRAY)
    gray = cv2.resize(gray, (112, 112), interpolation=cv2.INTER_AREA)
    return float(cv2.Laplacian(gray, cv2.CV_64F).var())


def quality_issue(face: DetectedFace, settings: Settings) -> Optional[str]:
    if face.size_px < settings.min_face_px:
        return "FACE_TOO_SMALL"
    if face.blur < settings.blur_min:
        return "IMAGE_TOO_BLURRY"
    return None
