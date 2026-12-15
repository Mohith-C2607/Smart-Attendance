"""Cosine-similarity matching, threshold and duplicate guard (FR-ATT-04, FR-ATT-07, FR-ENR-06)."""
from __future__ import annotations

from dataclasses import dataclass
from typing import Optional, Sequence, Union

import numpy as np

EMBEDDING_DIM = 512
StudentId = Union[int, str]


@dataclass(frozen=True)
class FaceMatch:
    student_id: Optional[StudentId]
    score: float
    matched: bool
    flagged: bool = False
    flag_reason: Optional[str] = None


def l2_normalize(m: np.ndarray) -> np.ndarray:
    norms = np.linalg.norm(m, axis=-1, keepdims=True)
    return m / np.maximum(norms, 1e-12)


def match_faces(
    face_embeddings: np.ndarray,
    candidate_ids: Sequence[StudentId],
    candidate_matrix: np.ndarray,
    threshold: float,
    review_threshold: Optional[float] = None,
) -> list[FaceMatch]:
    """Best candidate per face.

    score >= threshold                  -> matched (auto present)
    review_threshold <= score < thresh  -> flagged LOW_CONFIDENCE with the suggested student (Teacher decides)
    otherwise                           -> unknown
    If two or more faces confidently claim the same student, none is auto-accepted: all are flagged
    DUPLICATE_MATCH (FR-ATT-07). A weak suggestion for a student who is already confidently matched
    elsewhere is dropped, because that face is more likely somebody else.
    """
    n = len(face_embeddings)
    if n == 0:
        return []
    if len(candidate_ids) == 0:
        return [FaceMatch(None, 0.0, False) for _ in range(n)]

    sims = l2_normalize(face_embeddings) @ l2_normalize(candidate_matrix).T
    best_idx = sims.argmax(axis=1)
    best = sims[np.arange(n), best_idx]

    results = []
    for i in range(n):
        sid, score = candidate_ids[best_idx[i]], float(best[i])
        if score >= threshold:
            results.append(FaceMatch(sid, score, True))
        elif review_threshold is not None and score >= review_threshold:
            results.append(FaceMatch(sid, score, False, True, "LOW_CONFIDENCE"))
        else:
            results.append(FaceMatch(None, score, False))

    claims: dict = {}
    for i, r in enumerate(results):
        if r.matched:
            claims.setdefault(r.student_id, []).append(i)
    confident = set(claims)
    for i, r in enumerate(results):
        if r.flag_reason == "LOW_CONFIDENCE" and r.student_id in confident:
            results[i] = FaceMatch(None, r.score, False)
    for student_id, idxs in claims.items():
        if len(idxs) > 1:
            for i in idxs:
                results[i] = FaceMatch(student_id, results[i].score, False, True, "DUPLICATE_MATCH")
    return results


def find_duplicates(
    template: np.ndarray,
    candidate_ids: Sequence[StudentId],
    candidate_matrix: np.ndarray,
    threshold: float,
    limit: int = 5,
) -> list[tuple[StudentId, float]]:
    """Existing students whose template is too close to a new one (FR-ENR-06)."""
    if len(candidate_ids) == 0:
        return []
    sims = (l2_normalize(candidate_matrix) @ l2_normalize(template.reshape(1, -1)).T).ravel()
    order = np.argsort(-sims)
    return [(candidate_ids[i], float(sims[i])) for i in order[:limit] if sims[i] >= threshold]
