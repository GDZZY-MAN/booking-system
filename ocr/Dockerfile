FROM python:3.11-slim
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 libglib2.0-0 libgl1 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY engine.py .
ENV PADDLE_PDX_CACHE_HOME=/home/ocr/.paddlex
ENV PADDLE_PDX_DISABLE_MODEL_SOURCE_CHECK=True PADDLE_PDX_MODEL_SOURCE=bos
RUN useradd --create-home --uid 10001 ocr
USER ocr
# Bake model weights into the image; inference never needs to upload a screenshot.
RUN python -c "from engine import create_engine; create_engine()"
COPY app.py .
EXPOSE 8091
CMD ["uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8091", "--workers", "1", "--limit-concurrency", "4", "--no-access-log"]
