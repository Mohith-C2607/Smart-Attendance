"""Request and response models (SRS 5.2, AI-01 to AI-03)."""
from __future__ import annotations

from typing import Optional, Union

from pydantic import BaseModel

StudentId = Union[int, str]


class Box(BaseModel):
    x: int
    y: int
    w: int
    h: int


class Candidate(BaseModel):
    studentId: StudentId
    template: list[float]


class FaceResult(BaseModel):
    box: Box
    # Set when matched, and also when flagged (the suggested student awaiting review).
    studentId: Optional[StudentId] = None
    score: float
    matched: bool
    flagged: bool = False
    flagReason: Optional[str] = None
    detScore: float


class RecognizeResponse(BaseModel):
    faces: list[FaceResult]
    imageWidth: int
    imageHeight: int
    threshold: float
    modelVersion: str
    processingMs: int


class EnrollQuality(BaseModel):
    imageIndex: int
    faceSizePx: int
    blurScore: float
    detScore: float


class DuplicateHit(BaseModel):
    studentId: StudentId
    score: float


class EnrollResponse(BaseModel):
    template: list[float]
    quality: list[EnrollQuality]
    duplicates: list[DuplicateHit]
    modelVersion: str


class DetectedBox(BaseModel):
    box: Box
    detScore: float


class DetectResponse(BaseModel):
    faces: list[DetectedBox]
    imageWidth: int
    imageHeight: int
    processingMs: int


class HealthResponse(BaseModel):
    status: str
    modelVersion: str
