import sqlite3
from datetime import datetime
from typing import List, Optional

from backend.config import DB_PATH
from backend.models.mistake import Mistake
from backend.models.notebook import Notebook
from backend.models.review_history import ReviewHistory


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
    last_review_time = datetime.fromisoformat(last_review_raw) if last_review_raw else None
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


def _row_to_review_history(row: sqlite3.Row) -> ReviewHistory:
    return ReviewHistory(
        id=row["id"],
        mistake_id=row["mistake_id"],
        review_time=datetime.fromisoformat(row["review_time"]),
        result=row["result"],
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
        cur.execute(
            """
            CREATE TABLE IF NOT EXISTS review_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                mistake_id INTEGER NOT NULL,
                review_time TEXT NOT NULL,
                result TEXT NOT NULL,
                FOREIGN KEY (mistake_id) REFERENCES mistake (id) ON DELETE CASCADE
            )
            """
        )
        _ensure_column(cur, "notebook", "user_id", "INTEGER")
        _ensure_column(cur, "mistake", "title", "TEXT NOT NULL DEFAULT ''")
        _ensure_column(cur, "mistake", "image_path", "TEXT")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_notebook_user_id ON notebook(user_id)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_mistake_notebook_id ON mistake(notebook_id)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_review_history_mistake_id ON review_history(mistake_id)")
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


def update_notebook(notebook_id: int, user_id: int, name: str) -> bool:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            UPDATE notebook
            SET name = ?
            WHERE id = ?
              AND user_id = ?
            """,
            (name, notebook_id, user_id),
        )
        conn.commit()
        return cur.rowcount > 0
    finally:
        conn.close()


def delete_notebook(notebook_id: int, user_id: int) -> bool:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute("BEGIN")
        cur.execute(
            """
            SELECT id
            FROM notebook
            WHERE id = ?
              AND user_id = ?
            """,
            (notebook_id, user_id),
        )
        if cur.fetchone() is None:
            conn.rollback()
            return False

        cur.execute(
            """
            DELETE FROM review_history
            WHERE mistake_id IN (
                SELECT id
                FROM mistake
                WHERE notebook_id = ?
            )
            """,
            (notebook_id,),
        )
        cur.execute("DELETE FROM mistake WHERE notebook_id = ?", (notebook_id,))
        cur.execute(
            """
            DELETE FROM notebook
            WHERE id = ?
              AND user_id = ?
            """,
            (notebook_id, user_id),
        )
        deleted = cur.rowcount > 0
        conn.commit()
        return deleted
    except Exception:
        conn.rollback()
        raise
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


def update_mistake(mistake_id: int, user_id: int, title: str, content: str) -> bool:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            UPDATE mistake
            SET title = ?,
                content = ?
            WHERE id IN (
                SELECT m.id
                FROM mistake AS m
                JOIN notebook AS n
                  ON n.id = m.notebook_id
                WHERE m.id = ?
                  AND n.user_id = ?
            )
            """,
            (title, content, mistake_id, user_id),
        )
        conn.commit()
        return cur.rowcount > 0
    finally:
        conn.close()


def update_mistake_image(mistake_id: int, user_id: int, image_path: str) -> bool:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            UPDATE mistake
            SET image_path = ?
            WHERE id IN (
                SELECT m.id
                FROM mistake AS m
                JOIN notebook AS n
                  ON n.id = m.notebook_id
                WHERE m.id = ?
                  AND n.user_id = ?
            )
            """,
            (image_path, mistake_id, user_id),
        )
        conn.commit()
        return cur.rowcount > 0
    finally:
        conn.close()


def delete_mistake(mistake_id: int, user_id: int) -> bool:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute("BEGIN")
        cur.execute(
            """
            SELECT m.id
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE m.id = ?
              AND n.user_id = ?
            """,
            (mistake_id, user_id),
        )
        if cur.fetchone() is None:
            conn.rollback()
            return False

        cur.execute("DELETE FROM review_history WHERE mistake_id = ?", (mistake_id,))
        cur.execute("DELETE FROM mistake WHERE id = ?", (mistake_id,))
        conn.commit()
        return cur.rowcount > 0
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def list_review_history_by_mistake(mistake_id: int, user_id: int) -> List[ReviewHistory]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT rh.id,
                   rh.mistake_id,
                   rh.review_time,
                   rh.result
            FROM review_history AS rh
            JOIN mistake AS m
              ON m.id = rh.mistake_id
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE rh.mistake_id = ?
              AND n.user_id = ?
            ORDER BY rh.review_time DESC, rh.id DESC
            """,
            (mistake_id, user_id),
        )
        rows = cur.fetchall()
        return [_row_to_review_history(row) for row in rows]
    finally:
        conn.close()


def get_latest_review_result(mistake_id: int, user_id: int) -> Optional[str]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT rh.result
            FROM review_history AS rh
            JOIN mistake AS m
              ON m.id = rh.mistake_id
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE rh.mistake_id = ?
              AND n.user_id = ?
            ORDER BY rh.review_time DESC, rh.id DESC
            LIMIT 1
            """,
            (mistake_id, user_id),
        )
        row = cur.fetchone()
        if row is None:
            return None
        return row["result"]
    finally:
        conn.close()


def mark_mistake_reviewed(mistake_id: int, user_id: int) -> bool:
    return record_review_feedback(mistake_id, user_id, result="correct")


def record_review_feedback(mistake_id: int, user_id: int, result: str) -> bool:
    if result not in {"correct", "wrong"}:
        raise ValueError("result must be 'correct' or 'wrong'")

    reviewed_at = datetime.utcnow().isoformat()
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute("BEGIN")
        if result == "correct":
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
        else:
            cur.execute(
                """
                UPDATE mistake
                SET review_count = review_count + 1,
                    error_count = error_count + 1,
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

        if cur.rowcount <= 0:
            conn.rollback()
            return False

        cur.execute(
            """
            INSERT INTO review_history (mistake_id, review_time, result)
            VALUES (?, ?, ?)
            """,
            (mistake_id, reviewed_at, result),
        )
        conn.commit()
        return True
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


init_db()
