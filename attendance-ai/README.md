# attendance-ai

Stateless FastAPI service: face detection and ArcFace recognition (InsightFace on ONNX Runtime, CPU).
Only the Spring Boot backend calls it. It has no database, writes no files, and never logs images or embeddings.

## Run

    python -m venv venv && source venv/bin/activate        # Windows: venv\Scripts\activate
    pip install -r requirements-dev.txt
    export AI_INTERNAL_KEY="$(python -c 'import secrets;print(secrets.token_urlsafe(32))')"
    uvicorn app.main:app --port 8000                        # first start downloads ~280 MB of models

    docker build -t attendance-ai . && docker run -e AI_INTERNAL_KEY=... attendance-ai

## Test

    AI_INTERNAL_KEY=test-internal-key-123456 pytest -q

`tests/test_integration.py` runs the real models on the sample photos bundled with the `insightface`
package and is skipped automatically if the models cannot be downloaded.

## API (header `X-Internal-Key` on everything except /health)

| Call | Input (multipart) | Output |
| --- | --- | --- |
| `GET /health` | none | `{status, modelVersion}` (503 while loading) |
| `POST /enroll` | `images` x3-5; optional `candidates`, `threshold` | `{template[512], quality[], duplicates[], modelVersion}` |
| `POST /detect` | `image` | `{faces[{box, detScore}], imageWidth, imageHeight, processingMs}`: boxes only, at `LIVE_DET_SIZE` (default 800), for the 1 s live refresh |
| `POST /recognize` | `image`; `candidates` (JSON list of `{studentId, template}`); optional `threshold` | `{faces[], imageWidth, imageHeight, threshold, modelVersion, processingMs}` |

Each recognized face: `{box{x,y,w,h}, studentId|null, score, matched, flagged, flagReason, detScore}`.

- `matched=true` means PRESENT can be set automatically.
- `flagged=true, matched=false` means two or more faces claimed the same student (`DUPLICATE_MATCH`, FR-ATT-07). `studentId` is the suggested student; the Teacher decides.
- `flagged=true, flagReason=LOW_CONFIDENCE` means the best match scored between `REVIEW_THRESHOLD` (0.28) and `MATCH_THRESHOLD` (0.40): a suggestion the Teacher confirms.
- `studentId=null, matched=false` means Unknown. `score` is still the best similarity seen.

Errors are HTTP 422 `{error, message, imageIndex?}` with codes `NO_FACE`, `MULTIPLE_FACES`, `FACE_TOO_SMALL`,
`IMAGE_TOO_BLURRY`, `INVALID_IMAGE`, plus `INCONSISTENT_IMAGES` (enrollment photos show different people) and
`INVALID_REQUEST`. A wrong key gives 401 `UNAUTHORIZED`.

## Tuning

- `MATCH_THRESHOLD` (default 0.40, NFR-ACC-03): tune on your own class photos; the backend can override it per request.
- `BLUR_MIN` (default 40): raise it if blurry enrollments slip through, lower it if good webcam images are rejected.
- Speed (NFR-PER-01): lower `DET_SIZE` (e.g. 640) or set `MODEL_NAME=buffalo_s` for a much faster recognizer.
  The model name is part of every stored template's `modelVersion`; changing it means re-enrolling (NFR-MNT-03).
