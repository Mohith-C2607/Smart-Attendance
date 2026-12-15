FROM python:3.11-slim AS builder
RUN apt-get update && apt-get install -y --no-install-recommends build-essential \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /build
COPY requirements.txt .
RUN pip install --no-cache-dir --prefix=/install -r requirements.txt

FROM python:3.11-slim
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 libglib2.0-0 \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --create-home --uid 10001 app
COPY --from=builder /install /usr/local
WORKDIR /srv
COPY app ./app
USER app
# Download the ArcFace model into the image so the container starts offline and fast.
ARG MODEL_NAME=buffalo_l
ENV MODEL_NAME=${MODEL_NAME}
RUN python -c "from insightface.app import FaceAnalysis; FaceAnalysis(name='${MODEL_NAME}', allowed_modules=['detection','recognition'], providers=['CPUExecutionProvider'])"
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD python -c "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://127.0.0.1:8000/health').status==200 else 1)"
# One worker: the model lives in memory once; concurrency is bounded inside the app.
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000", "--workers", "1"]
