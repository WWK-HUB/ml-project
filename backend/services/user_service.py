import sqlite3
from typing import Optional

from backend.config import DB_PATH
from werkzeug.security import check_password_hash, generate_password_hash

from backend.models.user import User


def get_connection() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


def init_user_table() -> None:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT NOT NULL UNIQUE,
                password TEXT NOT NULL
            )
            """
        )
        conn.commit()
    finally:
        conn.close()


def get_user_by_username(username: str) -> Optional[User]:
    normalized_username = username.strip()
    if not normalized_username:
        return None

    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            "SELECT id, username, password FROM users WHERE username = ?",
            (normalized_username,),
        )
        row = cur.fetchone()
        if row is None:
            return None
        return User(id=row["id"], username=row["username"], password=row["password"])
    finally:
        conn.close()


def get_user_by_id(user_id: int) -> Optional[User]:
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            "SELECT id, username, password FROM users WHERE id = ?",
            (user_id,),
        )
        row = cur.fetchone()
        if row is None:
            return None
        return User(id=row["id"], username=row["username"], password=row["password"])
    finally:
        conn.close()


def username_exists(username: str) -> bool:
    return get_user_by_username(username) is not None


def create_user(username: str, password: str) -> int:
    normalized_username = username.strip()
    if not normalized_username:
        raise ValueError("用户名不能为空")
    if not password:
        raise ValueError("密码不能为空")

    password_hash = generate_password_hash(password)
    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            "INSERT INTO users (username, password) VALUES (?, ?)",
            (normalized_username, password_hash),
        )
        conn.commit()
        return cur.lastrowid
    except sqlite3.IntegrityError as exc:
        raise ValueError("用户名已存在，请更换一个用户名") from exc
    finally:
        conn.close()


def verify_user(username: str, password: str) -> Optional[User]:
    if not username or not password:
        return None

    user = get_user_by_username(username)
    if user is None:
        return None
    if not check_password_hash(user.password, password):
        return None
    return user


init_user_table()
