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
SECRET_KEY = os.environ.get("SECRET_KEY", "dev-secret-key-change-me")
