from pathlib import Path
from uuid import uuid4

from flask import current_app, has_app_context
from PIL import Image, UnidentifiedImageError
from werkzeug.utils import secure_filename

from backend.config import UPLOAD_FOLDER


ALLOWED_IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".gif", ".webp"}
ALLOWED_IMAGE_MIME_PREFIX = "image/"
ALLOWED_FALLBACK_MIME_TYPES = {"application/octet-stream", ""}
Image.MAX_IMAGE_PIXELS = 20_000_000


def _active_upload_folder(upload_folder: Path | str | None = None) -> Path:
    if upload_folder is not None:
        return Path(upload_folder)
    if has_app_context():
        return Path(current_app.config.get("UPLOAD_FOLDER", UPLOAD_FOLDER))
    return UPLOAD_FOLDER


def get_image_extension(filename: str) -> str:
    safe_name = secure_filename(filename or "")
    extension = Path(safe_name).suffix.lower()
    if not extension:
        extension = Path(filename or "").suffix.lower()
    return extension


def validate_uploaded_image_file(uploaded_file) -> None:
    extension = get_image_extension(uploaded_file.filename or "")
    if extension not in ALLOWED_IMAGE_EXTENSIONS:
        raise ValueError("仅支持 png、jpg、jpeg、gif、webp 图片格式")

    mimetype = (getattr(uploaded_file, "mimetype", "") or "").lower()
    if (
        mimetype
        and not mimetype.startswith(ALLOWED_IMAGE_MIME_PREFIX)
        and mimetype not in ALLOWED_FALLBACK_MIME_TYPES
    ):
        raise ValueError("上传文件必须是图片")

    stream = uploaded_file.stream
    original_position = stream.tell() if stream.seekable() else None
    try:
        if original_position is not None:
            stream.seek(0)
        with Image.open(stream) as image:
            image.verify()
    except (UnidentifiedImageError, OSError, ValueError) as exc:
        raise ValueError("图片文件无法识别或已损坏") from exc
    finally:
        if original_position is not None:
            stream.seek(0)


def save_uploaded_image(uploaded_file, upload_folder: Path | str | None = None) -> str:
    validate_uploaded_image_file(uploaded_file)

    upload_dir = _active_upload_folder(upload_folder)
    upload_dir.mkdir(parents=True, exist_ok=True)

    extension = get_image_extension(uploaded_file.filename or "")
    filename = f"{uuid4().hex}{extension}"
    saved_path = upload_dir / filename
    uploaded_file.save(saved_path)
    return f"uploads/{filename}"


def delete_uploaded_image_file(
    image_path: str | None,
    upload_folder: Path | str | None = None,
) -> bool:
    if not image_path:
        return False

    normalized_path = image_path.replace("\\", "/").lstrip("/")
    if not normalized_path.startswith("uploads/"):
        return False

    upload_dir = _active_upload_folder(upload_folder).resolve()
    candidate = (upload_dir / normalized_path.removeprefix("uploads/")).resolve()
    if upload_dir not in candidate.parents and candidate != upload_dir:
        return False
    if not candidate.is_file():
        return False

    candidate.unlink()
    return True
