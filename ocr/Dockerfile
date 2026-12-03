FROM python:3.11-slim
RUN sed -i 's|http://deb.debian.org|https://mirrors.aliyun.com|g' /etc/apt/sources.list.d/debian.sources \
    && apt-get -o Acquire::Retries=3 -o Acquire::https::Timeout=30 update \
    && apt-get -o Acquire::Retries=3 -o Acquire::https::Timeout=30 install -y --no-install-recommends libgomp1 libglib2.0-0 libgl1 \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY requirements.txt .
ARG PIP_INDEX_URL=https://mirrors.aliyun.com/pypi/simple/
RUN pip install --no-cache-dir --index-url "$PIP_INDEX_URL" --timeout 60 --retries 5 -r requirements.txt
COPY --chmod=644 engine.py .
ENV PADDLE_PDX_CACHE_HOME=/home/ocr/.paddlex
ENV PADDLE_PDX_DISABLE_MODEL_SOURCE_CHECK=True PADDLE_PDX_MODEL_SOURCE=bos
RUN useradd --create-home --uid 10001 ocr
USER ocr
# Bake model weights into the image; inference never needs to upload a screenshot.
RUN python -c "from engine import create_engine; create_engine()"
COPY --chmod=644 app.py .
EXPOSE 8091
CMD ["uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8091", "--workers", "1", "--limit-concurrency", "4", "--no-access-log"]
