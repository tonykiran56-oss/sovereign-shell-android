"""
Sovereign Shell v5.0 — Minimal PC Bridge Reference Server (FastAPI)

Endpoints compatible with Sovereign Shell Android APK:
  - POST /api/v1/command      -> {"reply": "..."}
  - POST /api/v1/memory/sync  -> reads/writes SQLite memory.db (facts(id, fact, created_at))
  - GET  /api/v1/memory       -> returns all facts from memory.db
  - POST /api/v1/vision       -> accepts {"prompt": "...", "image_base64": "...", "mime_type": "image/jpeg"}
  - POST /api/v1/generate     -> accepts {"prompt": "...", "negative_prompt": "...", "width": 512, "height": 512, "steps": 20}

Run:
  pip install fastapi uvicorn requests
  python docs/pc_bridge_example.py
  # or: uvicorn pc_bridge_example:app --host 0.0.0.0 --port 8765
"""

from __future__ import annotations

import base64
import os
import sqlite3
from datetime import datetime, timezone
from typing import Any

import requests
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel

DB_PATH = os.environ.get("MEMORY_DB_PATH", "memory.db")
SD_WEBUI_URL = os.environ.get("SD_WEBUI_URL", "http://127.0.0.1:7860/sdapi/v1/txt2img")
VISION_OPENAI_URL = os.environ.get(
    "VISION_OPENAI_URL", "http://127.0.0.1:8080/v1/chat/completions"
)

app = FastAPI(title="Sovereign Shell PC Bridge v5.0")


def init_db() -> None:
    conn = sqlite3.connect(DB_PATH)
    conn.execute(
        """
        CREATE TABLE IF NOT EXISTS facts (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            fact TEXT NOT NULL,
            created_at TEXT NOT NULL
        )
        """
    )
    conn.commit()
    conn.close()


def normalize_fact(text: str) -> str:
    return " ".join(text.split()).lower()


init_db()


class CommandRequest(BaseModel):
    command: str
    args: dict[str, Any] = {}


class MemoryEntryPayload(BaseModel):
    id: str | None = None
    title: str | None = None
    content: str | None = None
    fact: str | None = None
    source: str | None = "phone"
    timestamp: int | None = None
    updatedAt: int | None = None


class MemorySyncRequest(BaseModel):
    entries: list[MemoryEntryPayload] = []


class VisionRequest(BaseModel):
    prompt: str = "Опиши изображение"
    image_base64: str
    mime_type: str = "image/jpeg"


class GenerateRequest(BaseModel):
    prompt: str
    negative_prompt: str = ""
    width: int = 512
    height: int = 512
    steps: int = 20


@app.post("/api/v1/command")
def handle_command(req: CommandRequest) -> dict[str, Any]:
    cmd = req.command.strip()
    if cmd.lower() in {"ping", "status", "статус"}:
        conn = sqlite3.connect(DB_PATH)
        count = conn.execute("SELECT COUNT(*) FROM facts").fetchone()[0]
        conn.close()
        return {"reply": f"PC Agent онлайн. Фактов в memory.db: {count}"}

    # Replace with your real mini_pc_agent command execution logic.
    return {"reply": f"Получена команда: {cmd}"}


@app.get("/api/v1/memory")
def get_memory() -> dict[str, Any]:
    conn = sqlite3.connect(DB_PATH)
    rows = conn.execute("SELECT id, fact, created_at FROM facts ORDER BY id DESC").fetchall()
    conn.close()
    return {
        "entries": [
            {
                "id": f"pc_{row[0]}",
                "title": row[1][:48],
                "content": row[1],
                "fact": row[1],
                "source": "pc",
                "created_at": row[2],
            }
            for row in rows
        ]
    }


@app.post("/api/v1/memory/sync")
def sync_memory(req: MemorySyncRequest) -> dict[str, Any]:
    conn = sqlite3.connect(DB_PATH)
    existing_rows = conn.execute("SELECT id, fact, created_at FROM facts").fetchall()
    existing_norm = {normalize_fact(row[1]) for row in existing_rows}

    now_iso = datetime.now(timezone.utc).isoformat()
    for item in req.entries:
        text = (item.content or item.fact or "").strip()
        if not text:
            continue
        key = normalize_fact(text)
        if key not in existing_norm:
            conn.execute(
                "INSERT INTO facts (fact, created_at) VALUES (?, ?)",
                (text, now_iso),
            )
            existing_norm.add(key)
    conn.commit()

    all_rows = conn.execute("SELECT id, fact, created_at FROM facts ORDER BY id DESC").fetchall()
    conn.close()

    return {
        "entries": [
            {
                "id": f"pc_{row[0]}",
                "title": row[1][:48],
                "content": row[1],
                "fact": row[1],
                "source": "pc",
                "created_at": row[2],
            }
            for row in all_rows
        ]
    }


@app.post("/api/v1/vision")
def analyze_image(req: VisionRequest) -> dict[str, Any]:
    # Proxy to an OpenAI-compatible multimodal llama-server (--mmproj) or VLM backend.
    payload = {
        "model": "local",
        "messages": [
            {
                "role": "user",
                "content": [
                    {"type": "text", "text": req.prompt},
                    {
                        "type": "image_url",
                        "image_url": {
                            "url": f"data:{req.mime_type};base64,{req.image_base64}"
                        },
                    },
                ],
            }
        ],
    }
    try:
        resp = requests.post(VISION_OPENAI_URL, json=payload, timeout=90)
        resp.raise_for_status()
        data = resp.json()
        reply = data["choices"][0]["message"]["content"]
        return {"reply": reply}
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Vision backend error: {exc}") from exc


@app.post("/api/v1/generate")
def generate_image(req: GenerateRequest) -> dict[str, Any]:
    # Proxy to local Stable Diffusion WebUI / Automatic1111 (api enabled: --api).
    payload = {
        "prompt": req.prompt,
        "negative_prompt": req.negative_prompt,
        "width": req.width,
        "height": req.height,
        "steps": req.steps,
    }
    try:
        resp = requests.post(SD_WEBUI_URL, json=payload, timeout=180)
        resp.raise_for_status()
        data = resp.json()
        images = data.get("images") or []
        if not images:
            raise HTTPException(status_code=502, detail="SD WebUI returned no images")
        raw_b64 = images[0].split(",", 1)[-1]
        # Validate base64
        base64.b64decode(raw_b64)
        return {"image_base64": raw_b64}
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Image generation error: {exc}") from exc


if __name__ == "__main__":
    import uvicorn

    port = int(os.environ.get("PORT", "8765"))
    uvicorn.run(app, host="0.0.0.0", port=port)

