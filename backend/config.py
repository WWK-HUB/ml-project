import os
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parent.parent
BACKEND_DIR = PROJECT_ROOT / "backend"
WEB_DIR = PROJECT_ROOT / "web"

TEMPLATE_FOLDER = WEB_DIR / "templates"
STATIC_FOLDER = WEB_DIR / "static"
UPLOAD_FOLDER = STATIC_FOLDER / "uploads"

DATA_DIR = BACKEND_DIR / "data"
DEFAULT_DB_PATH = DATA_DIR / "mistakes.db"
DB_PATH = Path(os.environ.get("MISTAKES_DB_PATH", DEFAULT_DB_PATH)).expanduser()

MEMORY_MODEL_PATH = BACKEND_DIR / "models" / "memory_model.pkl"


def _env_int(name: str, default: int) -> int:
    raw_value = os.environ.get(name)
    if raw_value is None:
        return default
    try:
        return int(raw_value)
    except ValueError as exc:
        raise RuntimeError(f"{name} must be an integer") from exc


SECRET_KEY = os.environ.get("SECRET_KEY")
if not SECRET_KEY:
    if os.environ.get("RENDER") or os.environ.get("FLASK_ENV") == "production":
        raise RuntimeError("SECRET_KEY must be set in production")
    SECRET_KEY = "dev-secret-key-change-me"

MAX_CONTENT_LENGTH = _env_int("MAX_CONTENT_LENGTH", 10 * 1024 * 1024)
SESSION_COOKIE_SECURE = os.environ.get(
    "SESSION_COOKIE_SECURE",
    "1" if os.environ.get("RENDER") or os.environ.get("FLASK_ENV") == "production" else "0",
).lower() in {"1", "true", "yes", "on"}
