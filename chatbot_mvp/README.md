# SSAFYBot RAG Server

This directory contains the Python RAG server used by the Spring Boot chatbot.

## What It Does

- Reads SSAFY PDF documents from `data/`.
- Splits documents into chunks.
- Creates embeddings with `sentence-transformers`.
- Stores vectors in local ChromaDB.
- Serves RAG answers through FastAPI.

## Directory Layout

```text
chatbot_mvp/
+-- data/
|   +-- *.pdf
+-- servers/
    +-- main.py
    +-- requirements.txt
```

Generated folders such as `chroma_data/`, `data/_processed/`, virtual environments, and Python caches are ignored by Git.

## Run

```powershell
cd chatbot_mvp\servers
python -m venv ssafybot
ssafybot\Scripts\activate
python -m pip install --upgrade pip
pip install -r requirements.txt
$env:GEMINI_API_KEY="YOUR_KEY"
python main.py
```

Open:

```text
http://localhost:8000/docs
```

Then run the Spring Boot app on `localhost:8080`.

Example:

```text
http://localhost:8080/ask?question=SSAFY%20documents
```

## Start Without Indexing

Use this only to check whether the FastAPI server starts:

```powershell
$env:RAG_SKIP_INDEX_ON_STARTUP="true"
python main.py
```

For real RAG answers, run without `RAG_SKIP_INDEX_ON_STARTUP`.
