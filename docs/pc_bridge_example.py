"""
Sovereign Shell v10.2 — PC Bridge Reference Server (FastAPI)

Endpoints compatible with Sovereign Shell Android APK:
  - GET  /health              -> {"status": "ok"}
  - POST /api/v1/command      -> {"reply": "..."}
  - POST /api/v1/memory/sync  -> reads/writes SQLite memory.db (facts(id, fact, created_at))
  - GET  /api/v1/memory       -> returns all facts from memory.db
  - POST /api/v1/vision       -> accepts {"prompt": "...", "image_base64": "...", "mime_type": "image/jpeg"}
  - POST /api/v1/file         -> accepts JSON {"filename", "content_base64", "mime_type"}
                                 or raw application/octet-stream (header X-Filename);
                                 parses .pdf, .docx, .xlsx, .zip (Zip Slip safe), .md, .txt, .py
                                 and returns {"text": "...", "source": "file:<name>", "filename": "...", "truncated": bool}

Install dependencies:
  pip install fastapi uvicorn requests pypdf python-docx openpyxl
  # optional fallback for complex PDFs:
  pip install pdfplumber

Run:
  set PC_AUTH_TOKEN=your-secret-token  # (export on Linux/macOS)
  python docs/pc_bridge_example.py
  # or: uvicorn pc_bridge_example:app --host 0.0.0.0 --port 8765
"""

from __future__ import annotations

import base64
import hmac
import io
import os
import re
import sqlite3
import tempfile
import zipfile
from datetime import datetime, timezone
from typing import Any

import requests
from fastapi import FastAPI, Header, HTTPException, Request
from pydantic import BaseModel

DB_PATH = os.environ.get("MEMORY_DB_PATH", "memory.db")
PC_AUTH_TOKEN = os.environ.get("PC_AUTH_TOKEN", "").strip()
VISION_OPENAI_URL = os.environ.get(
    "VISION_OPENAI_URL", "http://127.0.0.1:8080/v1/chat/completions"
)

MAX_FILE_BYTES = 15 * 1024 * 1024       # 15 MB decoded upload limit
MAX_ZIP_UNCOMPRESSED = 20 * 1024 * 1024  # 20 MB zip-bomb guard
MAX_ZIP_ENTRIES = 50
MAX_EXTRACTED_CHARS = 200_000
ZIP_ALLOWED_EXTS = {".py", ".md", ".markdown", ".txt", ".json", ".yaml", ".yml", ".csv", ".log"}

app = FastAPI(title="Sovereign Shell PC Bridge v10.2")


def verify_auth(authorization: str | None) -> None:
    if not PC_AUTH_TOKEN:
        return
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Bearer token")
    provided = authorization.removeprefix("Bearer ").strip()
    if not hmac.compare_digest(provided, PC_AUTH_TOKEN):
        raise HTTPException(status_code=403, detail="Invalid Bearer token")


def sanitize_filename(raw: str) -> str:
    base = os.path.basename((raw or "document.txt").replace("\\", "/")).strip()
    cleaned = re.sub(r"[^A-Za-zА-Яа-яЁё0-9._-]+", "_", base).strip("_")
    return (cleaned or "document.txt")[:80]


def make_source_tag(filename: str) -> str:
    lower = filename.lower()
    stem = os.path.splitext(lower)[0]
    if stem == "readme":
        return "readme"
    if stem in {"commands", "command"}:
        return "commands"
    if stem in {"notes", "note"}:
        return "notes"
    return f"file:{lower}"


def extract_pdf_text(data: bytes) -> str:
    errors: list[str] = []
    try:
        from pypdf import PdfReader  # type: ignore

        reader = PdfReader(io.BytesIO(data))
        pages = [p.extract_text() or "" for p in reader.pages]
        text = "\n\n".join(t.strip() for t in pages if t.strip())
        if text:
            return text
    except Exception as exc:
        errors.append(f"pypdf: {exc}")

    try:
        import pdfplumber  # type: ignore

        with pdfplumber.open(io.BytesIO(data)) as pdf:
            pages = [p.extract_text() or "" for p in pdf.pages]
        text = "\n\n".join(t.strip() for t in pages if t.strip())
        if text:
            return text
    except Exception as exc:
        errors.append(f"pdfplumber: {exc}")

    detail = "; ".join(errors) if errors else "no selectable text found"
    raise HTTPException(
        status_code=422,
        detail=f"Cannot extract PDF text ({detail}). Install pypdf or pdfplumber.",
    )


def extract_docx_text(data: bytes) -> str:
    try:
        from docx import Document  # type: ignore
    except ImportError as exc:
        raise HTTPException(
            status_code=501,
            detail="Install python-docx on PC to parse .docx files",
        ) from exc

    doc = Document(io.BytesIO(data))
    parts: list[str] = []
    for para in doc.paragraphs:
        t = para.text.strip()
        if t:
            parts.append(t)
    for table in doc.tables:
        for row in table.rows:
            cells = [c.text.strip().replace("\n", " ") for c in row.cells]
            if any(cells):
                parts.append(" | ".join(cells))
    return "\n\n".join(parts)


def extract_xlsx_text(data: bytes) -> str:
    try:
        import openpyxl  # type: ignore
    except ImportError as exc:
        raise HTTPException(
            status_code=501,
            detail="Install openpyxl on PC to parse .xlsx files",
        ) from exc

    wb = openpyxl.load_workbook(io.BytesIO(data), data_only=True, read_only=True)
    sections: list[str] = []
    try:
        for sheet_name in wb.sheetnames:
            ws = wb[sheet_name]
            rows_out: list[str] = [f"## Лист: {sheet_name}"]
            for row in ws.iter_rows(values_only=True):
                vals = ["" if v is None else str(v).strip() for v in row]
                if any(vals):
                    rows_out.append(" | ".join(vals))
            if len(rows_out) > 1:
                sections.append("\n".join(rows_out))
    finally:
        wb.close()
    return "\n\n".join(sections)


def extract_zip_text(data: bytes) -> str:
    """Safely extracts .py/.md/.txt files from ZIP with strict Zip Slip and zip-bomb protection."""
    parts: list[str] = []
    total_uncompressed = 0
    processed_files = 0

    with tempfile.TemporaryDirectory(prefix="sovereign_zip_") as tmpdir:
        base_real = os.path.realpath(tmpdir)
        try:
            with zipfile.ZipFile(io.BytesIO(data)) as zf:
                for info in zf.infolist():
                    if info.is_dir():
                        continue
                    processed_files += 1
                    if processed_files > MAX_ZIP_ENTRIES:
                        raise HTTPException(
                            status_code=413,
                            detail=f"ZIP exceeds max entry count ({MAX_ZIP_ENTRIES})",
                        )
                    # Zip Slip validation: forbid absolute paths, backslashes traversal, and escape out of tmpdir
                    member_name = info.filename.replace("\\", "/")
                    if member_name.startswith("/") or ".." in member_name.split("/"):
                        raise HTTPException(
                            status_code=400,
                            detail=f"Unsafe ZIP path rejected: {info.filename}",
                        )
                    target_path = os.path.realpath(os.path.join(base_real, member_name))
                    if os.path.commonpath([base_real, target_path]) != base_real:
                        raise HTTPException(
                            status_code=400,
                            detail=f"Zip Slip path rejected: {info.filename}",
                        )

                    ext = os.path.splitext(member_name)[1].lower()
                    if ext not in ZIP_ALLOWED_EXTS:
                        continue

                    total_uncompressed += info.file_size
                    if total_uncompressed > MAX_ZIP_UNCOMPRESSED:
                        raise HTTPException(
                            status_code=413,
                            detail="ZIP uncompressed content exceeds 20 MB limit",
                        )

                    with zf.open(info, "r") as member_fp:
                        raw = member_fp.read(MAX_ZIP_UNCOMPRESSED + 1)
                    if len(raw) > MAX_ZIP_UNCOMPRESSED:
                        raise HTTPException(
                            status_code=413,
                            detail="ZIP entry exceeds uncompressed limit",
                        )
                    decoded = raw.decode("utf-8", errors="replace").strip()
                    if decoded:
                        parts.append(f"### {member_name}\n{decoded}")
        except zipfile.BadZipFile as exc:
            raise HTTPException(status_code=400, detail=f"Invalid ZIP archive: {exc}") from exc

    return "\n\n".join(parts)


def parse_document_bytes(filename: str, data: bytes) -> str:
    if len(data) > MAX_FILE_BYTES:
        raise HTTPException(status_code=413, detail="File exceeds 15 MB limit")

    ext = os.path.splitext(filename)[1].lower()
    if ext == ".pdf":
        return extract_pdf_text(data)
    if ext == ".docx":
        return extract_docx_text(data)
    if ext == ".xlsx":
        return extract_xlsx_text(data)
    if ext == ".zip":
        return extract_zip_text(data)
    return data.decode("utf-8", errors="replace")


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


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/api/v1/command")
def handle_command(
    req: CommandRequest,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    verify_auth(authorization)
    cmd = req.command.strip()
    if cmd.lower() in {"ping", "status", "статус"}:
        conn = sqlite3.connect(DB_PATH)
        count = conn.execute("SELECT COUNT(*) FROM facts").fetchone()[0]
        conn.close()
        return {"reply": f"PC Agent онлайн. Фактов в memory.db: {count}"}

    if req.args.get("route") == "offload_27b":
        # Hook: forward complex prompt to your large local 27B model (e.g., Ollama / llama-server on PC)
        hint = req.args.get("model_hint", "27b")
        return {
            "reply": f"[Smart Offload → {hint}] Получен сложный запрос ({len(cmd)} симв.). Подключите вызов вашей 27B-модели в handle_command."
        }

    # Replace with your real mini_pc_agent command execution logic.
    return {"reply": f"Получена команда: {cmd}"}


@app.get("/api/v1/memory")
def get_memory(authorization: str | None = Header(default=None)) -> dict[str, Any]:
    verify_auth(authorization)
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
def sync_memory(
    req: MemorySyncRequest,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    verify_auth(authorization)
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
def analyze_image(
    req: VisionRequest,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    verify_auth(authorization)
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


@app.post("/api/v1/file")
async def parse_uploaded_file(
    request: Request,
    authorization: str | None = Header(default=None),
    x_filename: str | None = Header(default=None, alias="X-Filename"),
) -> dict[str, Any]:
    verify_auth(authorization)
    content_type = (request.headers.get("content-type") or "").lower()

    if "application/json" in content_type:
        body = await request.json()
        filename = sanitize_filename(str(body.get("filename") or x_filename or "document.txt"))
        b64 = str(body.get("content_base64") or "").strip()
        if not b64:
            raise HTTPException(status_code=400, detail="Missing content_base64")
        try:
            raw_bytes = base64.b64decode(b64, validate=True)
        except Exception as exc:
            raise HTTPException(status_code=400, detail=f"Invalid base64 payload: {exc}") from exc
    else:
        filename = sanitize_filename(x_filename or "document.txt")
        raw_bytes = await request.body()
        if not raw_bytes:
            raise HTTPException(status_code=400, detail="Empty file body")

    extracted = parse_document_bytes(filename, raw_bytes).strip()
    if not extracted:
        raise HTTPException(status_code=422, detail=f"No text extracted from {filename}")

    truncated = len(extracted) > MAX_EXTRACTED_CHARS
    if truncated:
        extracted = extracted[:MAX_EXTRACTED_CHARS]

    return {
        "text": extracted,
        "source": make_source_tag(filename),
        "filename": filename,
        "truncated": truncated,
    }


if __name__ == "__main__":
    import uvicorn

    port = int(os.environ.get("PORT", "8765"))
    uvicorn.run(app, host="0.0.0.0", port=port)
