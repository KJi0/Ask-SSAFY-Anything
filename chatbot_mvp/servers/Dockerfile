FROM python:3.11-slim

WORKDIR /app/chatbot_mvp/servers

RUN apt-get update && apt-get install -y --no-install-recommends \
    build-essential \
    curl \
    && rm -rf /var/lib/apt/lists/*

COPY servers/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . /app/chatbot_mvp

EXPOSE 8000

# 워커 수는 RAG_WORKERS 환경변수로 조절 (기본 2).
# 주의: 워커마다 임베딩/크로스인코더 모델이 메모리에 복제되므로
#       컨테이너 메모리/ GPU VRAM 한도에 맞춰 설정할 것.
ENV RAG_WORKERS=2
CMD uvicorn main:app --host 0.0.0.0 --port 8000 --workers ${RAG_WORKERS}