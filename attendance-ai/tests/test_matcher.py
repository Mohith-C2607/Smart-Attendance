import numpy as np

from app.matcher import EMBEDDING_DIM, find_duplicates, match_faces

rng = np.random.default_rng(7)


def vec():
    v = rng.normal(size=EMBEDDING_DIM).astype(np.float32)
    return v / np.linalg.norm(v)


def test_matches_best_candidate_above_threshold():
    a, b = vec(), vec()
    res = match_faces(np.vstack([a, b]), [1, 2], np.vstack([a, b]), 0.4)
    assert [r.student_id for r in res] == [1, 2]
    assert all(r.matched and not r.flagged for r in res)
    assert res[0].score > 0.99


def test_unknown_face_is_not_matched():
    res = match_faces(np.vstack([vec()]), [1, 2], np.vstack([vec(), vec()]), 0.4)
    assert res[0].student_id is None and not res[0].matched


def test_threshold_boundary():
    a = vec()
    assert match_faces(np.vstack([a]), [1], np.vstack([a]), 0.999)[0].matched
    other = vec()
    assert not match_faces(np.vstack([a]), [1], np.vstack([other]), 0.999)[0].matched


def test_two_faces_same_student_are_flagged_not_accepted():
    a = vec()
    noisy = a + 0.05 * vec()
    res = match_faces(np.vstack([a, noisy]), [9], np.vstack([a]), 0.4)
    assert all(r.flagged and not r.matched and r.student_id == 9 for r in res)
    assert res[0].flag_reason == "DUPLICATE_MATCH"


def test_empty_candidates_and_no_faces():
    res = match_faces(np.vstack([vec()]), [], np.zeros((0, EMBEDDING_DIM), np.float32), 0.4)
    assert len(res) == 1 and not res[0].matched
    assert match_faces(np.zeros((0, EMBEDDING_DIM)), [1], np.vstack([vec()]), 0.4) == []


def test_unnormalized_templates_are_handled():
    a = vec()
    res = match_faces(np.vstack([a]), [1], np.vstack([a * 37.0]), 0.4)
    assert res[0].matched and abs(res[0].score - 1.0) < 1e-4


def test_find_duplicates():
    a, b = vec(), vec()
    hits = find_duplicates(a, [1, 2], np.vstack([a, b]), 0.4)
    assert [h[0] for h in hits] == [1]


def at_similarity(a, sim):
    """A unit vector whose cosine similarity with `a` is exactly `sim`."""
    b = vec()
    o = b - (b @ a) * a
    o /= np.linalg.norm(o)
    return (sim * a + np.sqrt(1 - sim ** 2) * o).astype(np.float32)


def test_low_confidence_face_becomes_a_review_suggestion():
    a = vec()
    face = at_similarity(a, 0.33)
    r = match_faces(np.vstack([face]), [7], np.vstack([a]), 0.40, 0.28)[0]
    assert (r.student_id, r.matched, r.flagged, r.flag_reason) == (7, False, True, "LOW_CONFIDENCE")


def test_below_review_band_is_unknown_and_above_threshold_is_matched():
    a = vec()
    low = match_faces(np.vstack([at_similarity(a, 0.15)]), [7], np.vstack([a]), 0.40, 0.28)[0]
    assert low.student_id is None and not low.flagged
    high = match_faces(np.vstack([at_similarity(a, 0.55)]), [7], np.vstack([a]), 0.40, 0.28)[0]
    assert high.matched and not high.flagged


def test_weak_suggestion_is_dropped_when_student_is_confidently_matched_elsewhere():
    a = vec()
    faces = np.vstack([at_similarity(a, 0.80), at_similarity(a, 0.33)])
    r = match_faces(faces, [7], np.vstack([a]), 0.40, 0.28)
    assert r[0].matched and r[0].student_id == 7
    assert r[1].student_id is None and not r[1].flagged
