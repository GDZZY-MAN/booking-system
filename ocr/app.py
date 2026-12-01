import base64
import io
import threading
from contextlib import asynccontextmanager

import cv2
import numpy as np
from PIL import Image, UnidentifiedImageError
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from engine import create_engine

Image.MAX_IMAGE_PIXELS = 16_000_000
lock = threading.Lock()
engine = None


@asynccontextmanager
async def lifespan(app):
    global engine
    engine = create_engine()
    yield


app = FastAPI(lifespan=lifespan)


class Input(BaseModel):
    image: str = Field(max_length=8_000_000)


@app.get('/health')
def health():
    return {'ready': engine is not None}


@app.post('/recognize')
def recognize(body: Input):
    if not lock.acquire(blocking=False):
        raise HTTPException(429, '识别服务正在处理另一张图片，请稍后重试。')
    try:
        if not body.image.startswith(('data:image/png;base64,', 'data:image/jpeg;base64,')):
            raise HTTPException(400, '只支持PNG和JPG')
        try:
            raw = base64.b64decode(body.image.split(',', 1)[1], validate=True)
            if len(raw) > 5 * 1024 * 1024:
                raise HTTPException(400, '图片不能超过5MB')
            source = Image.open(io.BytesIO(raw))
            if source.width * source.height > 16_000_000:
                raise HTTPException(400, '请缩小图片至1600万像素以内')
            source = source.convert('RGB')
        except (ValueError, OSError, UnidentifiedImageError, Image.DecompressionBombError):
            raise HTTPException(400, '图片格式无效')
        pixels = np.array(source)
        # Keep thin Chinese character strokes intact; do not blur screenshot text.
        # Colored course cards often span multiple periods. Preserve their full
        # bounds so text near the top of a card does not imply a one-period class.
        hsv = cv2.cvtColor(pixels, cv2.COLOR_RGB2HSV)
        mask = cv2.inRange(hsv, np.array([0, 18, 90]), np.array([179, 255, 255]))
        mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, np.ones((3, 3), np.uint8))
        contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
        regions = []
        for contour in contours:
            x, y, w, h = cv2.boundingRect(contour)
            if source.width / 30 < w < source.width / 3 and h > 15 and w * h > 500:
                regions.append([float(x), float(y), float(x + w), float(y + h)])
        lines = []
        for result in engine.predict(cv2.cvtColor(pixels, cv2.COLOR_RGB2BGR)):
            data = result.json
            if isinstance(data, str):
                import json
                data = json.loads(data)
            data = data.get('res', data)
            for text, score, box in zip(data.get('rec_texts', []), data.get('rec_scores', []), data.get('rec_polys', [])):
                lines.append({'text': text, 'confidence': float(score), 'box': [[float(x), float(y)] for x, y in box]})
        return {'lines': lines, 'regions': regions, 'width': source.width, 'height': source.height,
                'warning': '请标出课程网格区域，并逐日核对课程及跨节课程；识别结果不会自动保存。'}
    finally:
        lock.release()
