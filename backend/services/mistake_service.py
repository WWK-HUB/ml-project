import sqlite3
from datetime import datetime, timedelta
from typing import Dict, List, Optional

from backend.config import DB_PATH
from backend.models.mistake import Mistake
from backend.models.notebook import Notebook
from backend.models.review_history import ReviewHistory
from backend.services.memory_service import calculate_forgetting_probability
from backend.services.upload_service import delete_uploaded_image_file


MISTAKE_SORTS = {
    "newest",
    "oldest",
    "forgetting_desc",
    "mistake_desc",
    "review_asc",
}

DIFFICULTY_LABELS = {
    "easy": "简单",
    "normal": "一般",
    "hard": "困难",
}

_DIFFICULTY_ALIASES = {
    "easy": "easy",
    "简单": "easy",
    "normal": "normal",
    "medium": "normal",
    "一般": "normal",
    "普通": "normal",
    "hard": "hard",
    "困难": "hard",
}


def normalize_difficulty(value: Optional[str]) -> str:
    raw_value = (value or "").strip()
    return _DIFFICULTY_ALIASES.get(raw_value.lower(), _DIFFICULTY_ALIASES.get(raw_value, "normal"))


def get_difficulty_label(value: Optional[str]) -> str:
    return DIFFICULTY_LABELS.get(normalize_difficulty(value), DIFFICULTY_LABELS["normal"])


def _clean_category_text(value: Optional[str]) -> str:
    return (value or "").strip()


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
        subject=row["subject"] or "",
        chapter=row["chapter"] or "",
        knowledge_point=row["knowledge_point"] or "",
        error_tags=row["error_tags"] or "",
        difficulty=normalize_difficulty(row["difficulty"]),
        created_at=created_at,
        error_count=row["error_count"],
        review_count=row["review_count"],
        last_review_time=last_review_time,
        is_favorite=bool(row["is_favorite"]),
    )


def _row_to_review_history(row: sqlite3.Row) -> ReviewHistory:
    return ReviewHistory(
        id=row["id"],
        mistake_id=row["mistake_id"],
        review_time=datetime.fromisoformat(row["review_time"]),
        result=row["result"],
    )


def _row_to_mistake_image(row: sqlite3.Row) -> dict:
    return {
        "id": row["id"],
        "mistake_id": row["mistake_id"],
        "image_path": row["image_path"],
        "created_at": row["created_at"],
        "sort_order": row["sort_order"],
    }


def _forgetting_probability(mistake: Mistake) -> float:
    try:
        return float(
            calculate_forgetting_probability(
                last_review_time=mistake.last_review_time,
                review_count=mistake.review_count,
                created_at=mistake.created_at,
            )
        )
    except Exception:
        return 0.0


def _unreferenced_image_paths(cur: sqlite3.Cursor, image_paths: List[str]) -> List[str]:
    unreferenced_paths = []
    for image_path in sorted({path for path in image_paths if path}):
        cur.execute(
            """
            SELECT
                (
                    SELECT COUNT(*)
                    FROM mistake_image
                    WHERE image_path = ?
                ) +
                (
                    SELECT COUNT(*)
                    FROM mistake
                    WHERE image_path = ?
                ) AS reference_count
            """,
            (image_path, image_path),
        )
        row = cur.fetchone()
        if row is not None and int(row["reference_count"]) == 0:
            unreferenced_paths.append(image_path)
    return unreferenced_paths


def _delete_uploaded_image_files(image_paths: List[str]) -> None:
    for image_path in image_paths:
        try:
            delete_uploaded_image_file(image_path)
        except OSError:
            pass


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
                subject TEXT NOT NULL DEFAULT '',
                chapter TEXT NOT NULL DEFAULT '',
                knowledge_point TEXT NOT NULL DEFAULT '',
                error_tags TEXT NOT NULL DEFAULT '',
                difficulty TEXT NOT NULL DEFAULT 'normal',
                created_at TEXT NOT NULL,
                error_count INTEGER NOT NULL DEFAULT 1,
                review_count INTEGER NOT NULL DEFAULT 0,
                last_review_time TEXT,
                is_favorite INTEGER NOT NULL DEFAULT 0,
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
        cur.execute(
            """
            CREATE TABLE IF NOT EXISTS mistake_image (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                mistake_id INTEGER NOT NULL,
                image_path TEXT NOT NULL,
                created_at TEXT NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (mistake_id) REFERENCES mistake (id) ON DELETE CASCADE
            )
            """
        )
        _ensure_column(cur, "notebook", "user_id", "INTEGER")
        _ensure_column(cur, "mistake", "title", "TEXT NOT NULL DEFAULT ''")
        _ensure_column(cur, "mistake", "image_path", "TEXT")
        _ensure_column(cur, "mistake", "subject", "TEXT NOT NULL DEFAULT ''")
        _ensure_column(cur, "mistake", "chapter", "TEXT NOT NULL DEFAULT ''")
        _ensure_column(cur, "mistake", "knowledge_point", "TEXT NOT NULL DEFAULT ''")
        _ensure_column(cur, "mistake", "error_tags", "TEXT NOT NULL DEFAULT ''")
        _ensure_column(cur, "mistake", "difficulty", "TEXT NOT NULL DEFAULT 'normal'")
        _ensure_column(cur, "mistake", "is_favorite", "INTEGER NOT NULL DEFAULT 0")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_notebook_user_id ON notebook(user_id)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_mistake_notebook_id ON mistake(notebook_id)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_mistake_subject ON mistake(subject)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_mistake_knowledge_point ON mistake(knowledge_point)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_mistake_is_favorite ON mistake(is_favorite)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_review_history_mistake_id ON review_history(mistake_id)")
        cur.execute("CREATE INDEX IF NOT EXISTS idx_mistake_image_mistake_id ON mistake_image(mistake_id)")
        cur.execute(
            """
            INSERT INTO mistake_image (mistake_id, image_path, created_at, sort_order)
            SELECT m.id, m.image_path, COALESCE(m.created_at, ?), 0
            FROM mistake AS m
            WHERE m.image_path IS NOT NULL
              AND m.image_path != ''
              AND NOT EXISTS (
                  SELECT 1
                  FROM mistake_image AS mi
                  WHERE mi.mistake_id = m.id
                    AND mi.image_path = m.image_path
              )
            """,
            (datetime.utcnow().isoformat(),),
        )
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


def get_stats_overview(user_id: int) -> dict:
    now = datetime.utcnow()
    today_start = datetime(now.year, now.month, now.day)
    week_start = today_start - timedelta(days=today_start.weekday())

    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute("SELECT COUNT(*) AS count FROM notebook WHERE user_id = ?", (user_id,))
        notebook_count = int(cur.fetchone()["count"])

        cur.execute(
            """
            SELECT m.id,
                   m.notebook_id,
                   m.title,
                   m.content,
                   m.image_path,
                   m.subject,
                   m.chapter,
                   m.knowledge_point,
                   m.error_tags,
                   m.difficulty,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time,
                   m.is_favorite
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE n.user_id = ?
            """,
            (user_id,),
        )
        mistakes = [_row_to_mistake(row) for row in cur.fetchall()]

        review_count_total = sum(mistake.review_count for mistake in mistakes)
        mistake_count_total = sum(mistake.error_count for mistake in mistakes)
        favorite_count = sum(1 for mistake in mistakes if mistake.is_favorite)
        reviewed_mistake_count = sum(1 for mistake in mistakes if mistake.review_count > 0)
        total_review_progress = (
            int(round(reviewed_mistake_count / len(mistakes) * 100))
            if mistakes
            else 0
        )
        probabilities = [_forgetting_probability(mistake) for mistake in mistakes]
        average_forgetting_probability = (
            sum(probabilities) / len(probabilities)
            if probabilities
            else 0.0
        )
        high_risk_count = sum(1 for probability in probabilities if probability >= 0.6)
        average_mastery = max(
            0,
            min(100, int(round(100 - average_forgetting_probability * 100))),
        )

        cur.execute(
            """
            SELECT COUNT(*) AS count
            FROM review_history AS rh
            JOIN mistake AS m
              ON m.id = rh.mistake_id
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE n.user_id = ?
              AND rh.review_time >= ?
            """,
            (user_id, today_start.isoformat()),
        )
        today_review_count = int(cur.fetchone()["count"])

        cur.execute(
            """
            SELECT COUNT(*) AS count
            FROM review_history AS rh
            JOIN mistake AS m
              ON m.id = rh.mistake_id
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE n.user_id = ?
              AND rh.review_time >= ?
            """,
            (user_id, week_start.isoformat()),
        )
        week_review_count = int(cur.fetchone()["count"])

        cur.execute(
            """
            SELECT COUNT(*) AS count
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE n.user_id = ?
              AND m.created_at >= ?
            """,
            (user_id, week_start.isoformat()),
        )
        week_new_mistake_count = int(cur.fetchone()["count"])

        return {
            "notebook_count": notebook_count,
            "mistake_count": len(mistakes),
            "review_count_total": review_count_total,
            "mistake_count_total": mistake_count_total,
            "favorite_count": favorite_count,
            "reviewed_mistake_count": reviewed_mistake_count,
            "total_review_progress": total_review_progress,
            "high_risk_count": high_risk_count,
            "average_forgetting_probability": round(average_forgetting_probability, 4),
            "average_mastery": average_mastery,
            "today_review_count": today_review_count,
            "week_new_mistake_count": week_new_mistake_count,
            "week_review_count": week_review_count,
        }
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
    image_paths_to_delete: List[str] = []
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
            SELECT image_path
            FROM mistake
            WHERE notebook_id = ?
              AND image_path IS NOT NULL
              AND image_path != ''
            UNION
            SELECT mi.image_path
            FROM mistake_image AS mi
            JOIN mistake AS m
              ON m.id = mi.mistake_id
            WHERE m.notebook_id = ?
            """,
            (notebook_id, notebook_id),
        )
        affected_image_paths = [row["image_path"] for row in cur.fetchall()]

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
        cur.execute(
            """
            DELETE FROM mistake_image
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
        if deleted:
            image_paths_to_delete = _unreferenced_image_paths(cur, affected_image_paths)
        conn.commit()
        if image_paths_to_delete:
            _delete_uploaded_image_files(image_paths_to_delete)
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
    subject: str = "",
    chapter: str = "",
    knowledge_point: str = "",
    error_tags: str = "",
    difficulty: str = "normal",
) -> int:
    if get_notebook_by_id(notebook_id, user_id) is None:
        raise ValueError("无权向该错题本添加错题")

    now = datetime.utcnow().isoformat()
    subject = _clean_category_text(subject)
    chapter = _clean_category_text(chapter)
    knowledge_point = _clean_category_text(knowledge_point)
    error_tags = _clean_category_text(error_tags)
    difficulty = normalize_difficulty(difficulty)
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute("BEGIN")
        cur.execute(
            """
            INSERT INTO mistake (
                notebook_id,
                title,
                content,
                image_path,
                subject,
                chapter,
                knowledge_point,
                error_tags,
                difficulty,
                created_at,
                error_count,
                review_count,
                last_review_time
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, 0, NULL)
            """,
            (
                notebook_id,
                title,
                content,
                image_path,
                subject,
                chapter,
                knowledge_point,
                error_tags,
                difficulty,
                now,
            ),
        )
        mistake_id = cur.lastrowid
        if image_path:
            cur.execute(
                """
                INSERT INTO mistake_image (mistake_id, image_path, created_at, sort_order)
                VALUES (?, ?, ?, 0)
                """,
                (mistake_id, image_path, now),
            )
        conn.commit()
        return mistake_id
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def list_mistakes_by_notebook(
    notebook_id: int,
    user_id: int,
    keyword: Optional[str] = None,
    sort: str = "newest",
    min_forgetting: Optional[float] = None,
) -> List[Mistake]:
    if sort not in MISTAKE_SORTS:
        raise ValueError("不支持的排序方式")

    order_by = {
        "newest": "m.created_at DESC, m.id DESC",
        "oldest": "m.created_at ASC, m.id ASC",
        "mistake_desc": "m.error_count DESC, m.created_at DESC, m.id DESC",
        "review_asc": "m.review_count ASC, m.created_at DESC, m.id DESC",
        "forgetting_desc": "m.created_at DESC, m.id DESC",
    }[sort]

    keyword = (keyword or "").strip()
    params = [notebook_id, user_id]
    keyword_clause = ""
    if keyword:
        keyword_clause = """
              AND (
                  m.title LIKE ?
                  OR m.content LIKE ?
                  OR m.chapter LIKE ?
                  OR m.knowledge_point LIKE ?
                  OR m.error_tags LIKE ?
              )
        """
        keyword_pattern = f"%{keyword}%"
        params.extend([keyword_pattern] * 5)

    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            f"""
            SELECT m.id,
                   m.notebook_id,
                   m.title,
                   m.content,
                   m.image_path,
                   m.subject,
                   m.chapter,
                   m.knowledge_point,
                   m.error_tags,
                   m.difficulty,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time,
                   m.is_favorite
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE m.notebook_id = ?
              AND n.user_id = ?
            {keyword_clause}
            ORDER BY {order_by}
            """,
            params,
        )
        rows = cur.fetchall()
        mistakes = [_row_to_mistake(row) for row in rows]
        if min_forgetting is not None:
            mistakes = [
                mistake
                for mistake in mistakes
                if _forgetting_probability(mistake) >= min_forgetting
            ]
        if sort == "forgetting_desc":
            mistakes.sort(key=_forgetting_probability, reverse=True)
        return mistakes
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
                   m.subject,
                   m.chapter,
                   m.knowledge_point,
                   m.error_tags,
                   m.difficulty,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time,
                   m.is_favorite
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


def set_mistake_favorite(mistake_id: int, user_id: int, is_favorite: bool) -> bool:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            UPDATE mistake
            SET is_favorite = ?
            WHERE id IN (
                SELECT m.id
                FROM mistake AS m
                JOIN notebook AS n
                  ON n.id = m.notebook_id
                WHERE m.id = ?
                  AND n.user_id = ?
            )
            """,
            (1 if is_favorite else 0, mistake_id, user_id),
        )
        conn.commit()
        return cur.rowcount > 0
    finally:
        conn.close()


def list_favorite_mistakes(user_id: int, limit: Optional[int] = None) -> List[Mistake]:
    params: list[object] = [user_id]
    limit_clause = ""
    if limit is not None:
        limit_clause = "LIMIT ?"
        params.append(max(int(limit), 0))

    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            f"""
            SELECT m.id,
                   m.notebook_id,
                   m.title,
                   m.content,
                   m.image_path,
                   m.subject,
                   m.chapter,
                   m.knowledge_point,
                   m.error_tags,
                   m.difficulty,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time,
                   m.is_favorite
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE n.user_id = ?
              AND m.is_favorite = 1
            ORDER BY m.created_at DESC, m.id DESC
            {limit_clause}
            """,
            params,
        )
        return [_row_to_mistake(row) for row in cur.fetchall()]
    finally:
        conn.close()


def get_learning_streak_days(user_id: int) -> int:
    today = datetime.utcnow().date()
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT activity_date
            FROM (
                SELECT substr(m.created_at, 1, 10) AS activity_date
                FROM mistake AS m
                JOIN notebook AS n
                  ON n.id = m.notebook_id
                WHERE n.user_id = ?
                UNION
                SELECT substr(rh.review_time, 1, 10) AS activity_date
                FROM review_history AS rh
                JOIN mistake AS m
                  ON m.id = rh.mistake_id
                JOIN notebook AS n
                  ON n.id = m.notebook_id
                WHERE n.user_id = ?
            )
            WHERE activity_date IS NOT NULL
              AND activity_date != ''
            ORDER BY activity_date DESC
            """,
            (user_id, user_id),
        )
        activity_dates = set()
        for row in cur.fetchall():
            try:
                activity_dates.add(datetime.fromisoformat(row["activity_date"]).date())
            except ValueError:
                continue
    finally:
        conn.close()

    streak = 0
    current_day = today
    while current_day in activity_dates:
        streak += 1
        current_day -= timedelta(days=1)
    return streak


def update_mistake(
    mistake_id: int,
    user_id: int,
    title: str,
    content: str,
    subject: Optional[str] = None,
    chapter: Optional[str] = None,
    knowledge_point: Optional[str] = None,
    error_tags: Optional[str] = None,
    difficulty: Optional[str] = None,
) -> bool:
    subject_value = None if subject is None else _clean_category_text(subject)
    chapter_value = None if chapter is None else _clean_category_text(chapter)
    knowledge_point_value = None if knowledge_point is None else _clean_category_text(knowledge_point)
    error_tags_value = None if error_tags is None else _clean_category_text(error_tags)
    difficulty_value = None if difficulty is None else normalize_difficulty(difficulty)

    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            UPDATE mistake
            SET title = ?,
                content = ?,
                subject = COALESCE(?, subject),
                chapter = COALESCE(?, chapter),
                knowledge_point = COALESCE(?, knowledge_point),
                error_tags = COALESCE(?, error_tags),
                difficulty = COALESCE(?, difficulty)
            WHERE id IN (
                SELECT m.id
                FROM mistake AS m
                JOIN notebook AS n
                  ON n.id = m.notebook_id
                WHERE m.id = ?
                  AND n.user_id = ?
            )
            """,
            (
                title,
                content,
                subject_value,
                chapter_value,
                knowledge_point_value,
                error_tags_value,
                difficulty_value,
                mistake_id,
                user_id,
            ),
        )
        conn.commit()
        return cur.rowcount > 0
    finally:
        conn.close()


def list_mistake_images(mistake_id: int, user_id: int) -> List[dict]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT mi.id,
                   mi.mistake_id,
                   mi.image_path,
                   mi.created_at,
                   mi.sort_order
            FROM mistake_image AS mi
            JOIN mistake AS m
              ON m.id = mi.mistake_id
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE mi.mistake_id = ?
              AND n.user_id = ?
            ORDER BY mi.sort_order ASC, mi.id ASC
            """,
            (mistake_id, user_id),
        )
        return [_row_to_mistake_image(row) for row in cur.fetchall()]
    finally:
        conn.close()


def list_mistake_images_map(mistake_ids: List[int], user_id: int) -> Dict[int, List[dict]]:
    if not mistake_ids:
        return {}

    placeholders = ",".join("?" for _ in mistake_ids)
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            f"""
            SELECT mi.id,
                   mi.mistake_id,
                   mi.image_path,
                   mi.created_at,
                   mi.sort_order
            FROM mistake_image AS mi
            JOIN mistake AS m
              ON m.id = mi.mistake_id
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE mi.mistake_id IN ({placeholders})
              AND n.user_id = ?
            ORDER BY mi.mistake_id ASC, mi.sort_order ASC, mi.id ASC
            """,
            [*mistake_ids, user_id],
        )
        result: Dict[int, List[dict]] = {mistake_id: [] for mistake_id in mistake_ids}
        for row in cur.fetchall():
            image = _row_to_mistake_image(row)
            result.setdefault(image["mistake_id"], []).append(image)
        return result
    finally:
        conn.close()


def add_mistake_image(mistake_id: int, user_id: int, image_path: str) -> Optional[int]:
    now = datetime.utcnow().isoformat()
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute("BEGIN")
        cur.execute(
            """
            SELECT m.image_path
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE m.id = ?
              AND n.user_id = ?
            """,
            (mistake_id, user_id),
        )
        mistake_row = cur.fetchone()
        if mistake_row is None:
            conn.rollback()
            return None

        cur.execute(
            """
            SELECT COALESCE(MAX(sort_order), -1) + 1 AS next_order
            FROM mistake_image
            WHERE mistake_id = ?
            """,
            (mistake_id,),
        )
        sort_order = int(cur.fetchone()["next_order"])

        cur.execute(
            """
            INSERT INTO mistake_image (mistake_id, image_path, created_at, sort_order)
            VALUES (?, ?, ?, ?)
            """,
            (mistake_id, image_path, now, sort_order),
        )
        image_id = cur.lastrowid

        if not mistake_row["image_path"]:
            cur.execute(
                "UPDATE mistake SET image_path = ? WHERE id = ?",
                (image_path, mistake_id),
            )

        conn.commit()
        return image_id
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def update_mistake_image(mistake_id: int, user_id: int, image_path: str) -> Optional[int]:
    return add_mistake_image(mistake_id, user_id, image_path)


def delete_mistake_image(image_id: int, user_id: int) -> bool:
    conn = get_connection()
    image_paths_to_delete: List[str] = []
    try:
        cur = conn.cursor()
        cur.execute("BEGIN")
        cur.execute(
            """
            SELECT mi.mistake_id,
                   mi.image_path
            FROM mistake_image AS mi
            JOIN mistake AS m
              ON m.id = mi.mistake_id
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE mi.id = ?
              AND n.user_id = ?
            """,
            (image_id, user_id),
        )
        row = cur.fetchone()
        if row is None:
            conn.rollback()
            return False

        mistake_id = row["mistake_id"]
        image_path = row["image_path"]
        cur.execute("DELETE FROM mistake_image WHERE id = ?", (image_id,))

        cur.execute("SELECT image_path FROM mistake WHERE id = ?", (mistake_id,))
        mistake_row = cur.fetchone()
        if mistake_row is not None and mistake_row["image_path"] == image_path:
            cur.execute(
                """
                SELECT image_path
                FROM mistake_image
                WHERE mistake_id = ?
                ORDER BY sort_order ASC, id ASC
                LIMIT 1
                """,
                (mistake_id,),
            )
            next_row = cur.fetchone()
            cur.execute(
                "UPDATE mistake SET image_path = ? WHERE id = ?",
                (next_row["image_path"] if next_row else None, mistake_id),
            )

        image_paths_to_delete = _unreferenced_image_paths(cur, [image_path])
        conn.commit()
        if image_paths_to_delete:
            _delete_uploaded_image_files(image_paths_to_delete)
        return True
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def delete_mistake(mistake_id: int, user_id: int) -> bool:
    conn = get_connection()
    image_paths_to_delete: List[str] = []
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

        cur.execute(
            """
            SELECT image_path
            FROM mistake
            WHERE id = ?
              AND image_path IS NOT NULL
              AND image_path != ''
            UNION
            SELECT image_path
            FROM mistake_image
            WHERE mistake_id = ?
            """,
            (mistake_id, mistake_id),
        )
        affected_image_paths = [row["image_path"] for row in cur.fetchall()]

        cur.execute("DELETE FROM review_history WHERE mistake_id = ?", (mistake_id,))
        cur.execute("DELETE FROM mistake_image WHERE mistake_id = ?", (mistake_id,))
        cur.execute("DELETE FROM mistake WHERE id = ?", (mistake_id,))
        deleted = cur.rowcount > 0
        if deleted:
            image_paths_to_delete = _unreferenced_image_paths(cur, affected_image_paths)
        conn.commit()
        if image_paths_to_delete:
            _delete_uploaded_image_files(image_paths_to_delete)
        return deleted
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
