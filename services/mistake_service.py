import sqlite3
from datetime import datetime
from pathlib import Path
from typing import List, Optional

from models.mistake import Mistake
from models.notebook import Notebook


DB_PATH = Path(__file__).resolve().parent.parent / "mistakes.db"


def get_connection() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON")
    return conn


def _ensure_column(cur: sqlite3.Cursor, table_name: str, column_name: str, definition: str) -> None:
    cur.execute(f"PRAGMA table_info({table_name})")
    columns = {row[1] for row in cur.fetchall()}
    if column_name not in columns:
        cur.execute(f"ALTER TABLE {table_name} ADD COLUMN {column_name} {definition}")


def _row_to_notebook(row: sqlite3.Row) -> Notebook:
    return Notebook(
        id=row["id"],
        user_id=row["user_id"],
        name=row["name"],
    )


def _row_to_mistake(row: sqlite3.Row) -> Mistake:
    created_at = datetime.fromisoformat(row["created_at"])
    last_review_raw: Optional[str] = row["last_review_time"]
    last_review_time = (
        datetime.fromisoformat(last_review_raw) if last_review_raw else None
    )
    return Mistake(
        id=row["id"],
        notebook_id=row["notebook_id"],
        title=row["title"] or "未命名错题",
        content=row["content"],
        image_path=row["image_path"],
        created_at=created_at,
        error_count=row["error_count"],
        review_count=row["review_count"],
        last_review_time=last_review_time,
    )


def init_db() -> None:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            CREATE TABLE IF NOT EXISTS notebook (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER,
                name TEXT NOT NULL
            )
            """
        )
        cur.execute(
            """
            CREATE TABLE IF NOT EXISTS mistake (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                notebook_id INTEGER NOT NULL,
                title TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL,
                image_path TEXT,
                created_at TEXT NOT NULL,
                error_count INTEGER NOT NULL DEFAULT 1,
                review_count INTEGER NOT NULL DEFAULT 0,
                last_review_time TEXT,
                FOREIGN KEY (notebook_id) REFERENCES notebook (id)
            )
            """
        )
        _ensure_column(cur, "notebook", "user_id", "INTEGER")
        _ensure_column(cur, "mistake", "title", "TEXT NOT NULL DEFAULT ''")
        _ensure_column(cur, "mistake", "image_path", "TEXT")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_notebook_user_id ON notebook(user_id)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_mistake_notebook_id ON mistake(notebook_id)")
        conn.commit()
    finally:
        conn.close()


def create_notebook(name: str, user_id: int) -> int:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            "INSERT INTO notebook (user_id, name) VALUES (?, ?)",
            (user_id, name),
        )
        conn.commit()
        return cur.lastrowid
    finally:
        conn.close()


def list_notebooks(user_id: int) -> List[Notebook]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            "SELECT id, user_id, name FROM notebook WHERE user_id = ? ORDER BY id DESC",
            (user_id,),
        )
        rows = cur.fetchall()
        return [_row_to_notebook(row) for row in rows]
    finally:
        conn.close()


def get_notebook_by_id(notebook_id: int, user_id: int) -> Optional[Notebook]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT id, user_id, name
            FROM notebook
            WHERE id = ? AND user_id = ?
            """,
            (notebook_id, user_id),
        )
        row = cur.fetchone()
        if row is None:
            return None
        return _row_to_notebook(row)
    finally:
        conn.close()


def create_mistake(
    notebook_id: int,
    user_id: int,
    title: str,
    content: str,
    image_path: Optional[str] = None,
) -> int:
    if get_notebook_by_id(notebook_id, user_id) is None:
        raise ValueError("无权向该错题本添加错题")

    now = datetime.utcnow().isoformat()
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            INSERT INTO mistake (
                notebook_id,
                title,
                content,
                image_path,
                created_at,
                error_count,
                review_count,
                last_review_time
            )
            VALUES (?, ?, ?, ?, ?, 1, 0, NULL)
            """,
            (notebook_id, title, content, image_path, now),
        )
        conn.commit()
        return cur.lastrowid
    finally:
        conn.close()


def list_mistakes_by_notebook(notebook_id: int, user_id: int) -> List[Mistake]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT m.id,
                   m.notebook_id,
                   m.title,
                   m.content,
                   m.image_path,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE m.notebook_id = ?
              AND n.user_id = ?
            ORDER BY m.id DESC
            """,
            (notebook_id, user_id),
        )
        rows = cur.fetchall()
        return [_row_to_mistake(row) for row in rows]
    finally:
        conn.close()


def get_mistake_by_id(mistake_id: int, user_id: int) -> Optional[Mistake]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT m.id,
                   m.notebook_id,
                   m.title,
                   m.content,
                   m.image_path,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE m.id = ?
              AND n.user_id = ?
            """,
            (mistake_id, user_id),
        )
        row = cur.fetchone()
        if row is None:
            return None
        return _row_to_mistake(row)
    finally:
        conn.close()


def mark_mistake_reviewed(mistake_id: int, user_id: int) -> bool:
    reviewed_at = datetime.utcnow().isoformat()
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            UPDATE mistake
            SET review_count = review_count + 1,
                last_review_time = ?
            WHERE id IN (
                SELECT m.id
                FROM mistake AS m
                JOIN notebook AS n
                  ON n.id = m.notebook_id
                WHERE m.id = ?
                  AND n.user_id = ?
            )
            """,
            (reviewed_at, mistake_id, user_id),
        )
        conn.commit()
        return cur.rowcount > 0
    finally:
        conn.close()


init_db()
