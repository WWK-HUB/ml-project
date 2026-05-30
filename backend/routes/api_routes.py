from functools import wraps
from pathlib import Path
from uuid import uuid4

from flask import Blueprint, current_app, jsonify, request, session, url_for
from werkzeug.exceptions import HTTPException
from werkzeug.utils import secure_filename

from backend.services.analysis_service import generate_rule_based_ai_analysis
from backend.services.memory_service import calculate_forgetting_probability
from backend.services.mistake_service import (
    MISTAKE_SORTS,
    create_mistake as create_mistake_service,
    create_notebook as create_notebook_service,
    delete_mistake_image as delete_mistake_image_service,
    delete_notebook as delete_notebook_service,
    delete_mistake as delete_mistake_service,
    get_difficulty_label,
    get_learning_streak_days,
    get_mistake_by_id,
    get_notebook_by_id,
    get_stats_overview,
    list_favorite_mistakes,
    list_mistake_images,
    list_mistake_images_map,
    list_mistakes_by_notebook,
    list_notebooks,
    record_review_feedback,
    set_mistake_favorite,
    update_notebook as update_notebook_service,
    update_mistake_image,
    update_mistake as update_mistake_service,
)
from backend.services.recommend_service import get_today_recommendations
from backend.services.user_service import create_user, get_user_by_id, username_exists, verify_user


api_bp = Blueprint("api", __name__, url_prefix="/api")
ALLOWED_IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".gif", ".webp"}


def _success(data=None, status_code: int = 200):
    return jsonify({"success": True, "data": data}), status_code


def _error(message: str, status_code: int = 400):
    return jsonify({"success": False, "message": message}), status_code


def _get_json_data():
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return None
    return data


def _serialize_user(user):
    return {
        "id": user.id,
        "username": user.username,
    }


def _serialize_notebook(notebook):
    return {
        "id": notebook.id,
        "user_id": notebook.user_id,
        "name": notebook.name,
    }


def _format_datetime(value):
    if value is None:
        return None
    return value.isoformat()


def _image_url(image_path):
    if not image_path:
        return None
    return url_for("static", filename=image_path, _external=True)


def _serialize_image(image):
    return {
        "id": image["id"],
        "mistake_id": image["mistake_id"],
        "image_path": image["image_path"],
        "image_url": _image_url(image["image_path"]),
        "created_at": image["created_at"],
        "sort_order": image["sort_order"],
    }


def _serialize_mistake(mistake, images=None):
    forgetting_probability = None
    try:
        forgetting_probability = int(
            round(
                calculate_forgetting_probability(
                    last_review_time=mistake.last_review_time,
                    review_count=mistake.review_count,
                    created_at=mistake.created_at,
                )
                * 100
            )
        )
    except Exception as exc:
        current_app.logger.warning("Failed to calculate forgetting probability: %s", exc)

    image_items = [_serialize_image(image) for image in (images or [])]
    image_path = mistake.image_path
    if not image_path and image_items:
        image_path = image_items[0]["image_path"]

    return {
        "id": mistake.id,
        "notebook_id": mistake.notebook_id,
        "title": mistake.title,
        "question": mistake.title,
        "content": mistake.content,
        "answer": mistake.content,
        "image_path": image_path,
        "image_url": _image_url(image_path),
        "images": image_items,
        "image_count": len(image_items),
        "subject": mistake.subject,
        "chapter": mistake.chapter,
        "knowledge_point": mistake.knowledge_point,
        "knowledgePoint": mistake.knowledge_point,
        "error_tags": mistake.error_tags,
        "errorTags": mistake.error_tags,
        "difficulty": mistake.difficulty,
        "difficulty_label": get_difficulty_label(mistake.difficulty),
        "difficultyLabel": get_difficulty_label(mistake.difficulty),
        "created_at": _format_datetime(mistake.created_at),
        "error_count": mistake.error_count,
        "mistake_count": mistake.error_count,
        "review_count": mistake.review_count,
        "last_review_time": _format_datetime(mistake.last_review_time),
        "forgetting_probability": forgetting_probability,
        "is_favorite": bool(mistake.is_favorite),
        "isFavorite": bool(mistake.is_favorite),
    }


def _parse_min_forgetting(raw_value):
    if raw_value is None or raw_value.strip() == "":
        return None, None

    try:
        value = float(raw_value)
    except ValueError:
        return None, "min_forgetting 必须是数字"

    if value < 0:
        return None, "min_forgetting 不能小于 0"
    if value > 1:
        if value <= 100:
            value = value / 100.0
        else:
            return None, "min_forgetting 不能大于 100"
    return value, None


def _parse_bool(value, default: bool = False) -> bool:
    if value is None:
        return default
    if isinstance(value, bool):
        return value
    if isinstance(value, (int, float)):
        return bool(value)
    text = str(value).strip().lower()
    if text in {"1", "true", "yes", "on", "favorite", "收藏"}:
        return True
    if text in {"0", "false", "no", "off", "unfavorite", "取消收藏"}:
        return False
    return default


def _calculate_forgetting_probability(mistake) -> float:
    return float(
        calculate_forgetting_probability(
            last_review_time=mistake.last_review_time,
            review_count=mistake.review_count,
            created_at=mistake.created_at,
        )
    )


def _safe_calculate_forgetting_probability(mistake) -> float:
    try:
        return _calculate_forgetting_probability(mistake)
    except Exception as exc:
        current_app.logger.warning("Failed to calculate forgetting probability: %s", exc)
        return 0.0


def _round_probability(value) -> float:
    return round(float(value or 0.0), 4)


def _serialize_forgetting(mistake):
    return {
        "mistake_id": mistake.id,
        "forgetting_probability": _round_probability(_safe_calculate_forgetting_probability(mistake)),
        "review_count": mistake.review_count,
        "mistake_count": mistake.error_count,
        "error_count": mistake.error_count,
        "created_at": _format_datetime(mistake.created_at),
        "last_reviewed_at": _format_datetime(mistake.last_review_time),
        "last_review_time": _format_datetime(mistake.last_review_time),
    }


def _serialize_recommendation(item):
    mistake_id = item.get("id") or item.get("mistake_id")
    title = item.get("title") or item.get("question") or "未命名错题"
    content = item.get("content") or item.get("answer") or ""
    image_path = item.get("image_path")
    mistake_count = item.get("mistake_count", item.get("error_count", 0))

    data = {
        "id": mistake_id,
        "mistake_id": mistake_id,
        "notebook_id": item.get("notebook_id"),
        "notebook_name": item.get("notebook_name"),
        "title": title,
        "question": title,
        "content": content,
        "answer": content,
        "image_path": image_path,
        "image_url": _image_url(image_path),
        "subject": item.get("subject", ""),
        "chapter": item.get("chapter", ""),
        "knowledge_point": item.get("knowledge_point", ""),
        "knowledgePoint": item.get("knowledge_point", ""),
        "error_tags": item.get("error_tags", ""),
        "errorTags": item.get("error_tags", ""),
        "difficulty": item.get("difficulty", "normal"),
        "difficulty_label": item.get("difficulty_label") or get_difficulty_label(item.get("difficulty")),
        "difficultyLabel": item.get("difficulty_label") or get_difficulty_label(item.get("difficulty")),
        "review_count": item.get("review_count", 0),
        "mistake_count": mistake_count,
        "error_count": mistake_count,
        "forgetting_probability": _round_probability(item.get("forgetting_probability", 0.0)),
        "forgetting_probability_percent": item.get("forgetting_probability_percent"),
        "created_at": item.get("created_at"),
        "last_reviewed_at": item.get("last_reviewed_at") or item.get("last_review_time"),
        "is_favorite": bool(item.get("is_favorite", False)),
        "isFavorite": bool(item.get("is_favorite", False)),
        "review_gap_days": item.get("review_gap_days"),
        "recommendation_reason": item.get("recommendation_reason", ""),
        "recommendationReason": item.get("recommendation_reason", ""),
        "recommendation_reasons": item.get("recommendation_reasons", []),
        "recommendationReasons": item.get("recommendation_reasons", []),
    }

    for key in (
        "mastery_score",
        "mastery_label",
        "priority_score",
        "priority_label",
        "forgetting_probability_percent",
        "review_gap_days",
    ):
        if key in item:
            data[key] = item[key]

    return data


def _get_text_field(data, *names):
    for name in names:
        value = data.get(name)
        if value is not None:
            return str(value).strip()
    return ""


def _get_optional_text_field(data, *names):
    for name in names:
        if name in data and data[name] is not None:
            return str(data[name]).strip()
    return None


def _get_image_extension(filename: str) -> str:
    safe_name = secure_filename(filename or "")
    extension = Path(safe_name).suffix.lower()
    if not extension:
        extension = Path(filename or "").suffix.lower()
    return extension


def _save_uploaded_image(uploaded_file) -> str:
    extension = _get_image_extension(uploaded_file.filename or "")
    if extension not in ALLOWED_IMAGE_EXTENSIONS:
        raise ValueError("仅支持 png、jpg、jpeg、gif、webp 图片格式")

    upload_dir = Path(
        current_app.config.get(
            "UPLOAD_FOLDER",
            Path(current_app.static_folder or "") / "uploads",
        )
    )
    upload_dir.mkdir(parents=True, exist_ok=True)

    filename = f"{uuid4().hex}{extension}"
    saved_path = upload_dir / filename
    uploaded_file.save(saved_path)
    return f"uploads/{filename}"


def _uploaded_image_files():
    files = []
    for field_name in ("image", "images"):
        files.extend(request.files.getlist(field_name))
    return [file for file in files if file is not None and file.filename]


def _validate_uploaded_image_files(uploaded_files):
    for uploaded_file in uploaded_files:
        extension = _get_image_extension(uploaded_file.filename or "")
        if extension not in ALLOWED_IMAGE_EXTENSIONS:
            raise ValueError("仅支持 png、jpg、jpeg、gif、webp 图片格式")


def _current_user():
    user_id = session.get("user_id")
    if user_id is None:
        return None

    try:
        user = get_user_by_id(int(user_id))
    except (TypeError, ValueError):
        user = None

    if user is None:
        session.clear()

    return user


def api_login_required(view_func):
    @wraps(view_func)
    def wrapped_view(*args, **kwargs):
        user = _current_user()
        if user is None:
            return _error("请先登录", 401)
        return view_func(user, *args, **kwargs)

    return wrapped_view


@api_bp.app_errorhandler(HTTPException)
def handle_http_error(error):
    if not request.path.startswith("/api"):
        return error
    return _error(error.description or error.name, error.code or 500)


@api_bp.errorhandler(Exception)
def handle_unexpected_error(error):
    current_app.logger.exception("Unhandled API error: %s", error)
    return _error("服务器内部错误", 500)


@api_bp.post("/register")
def register():
    data = _get_json_data()
    if data is None:
        return _error("请求体必须是 JSON 对象", 400)

    username = str(data.get("username") or "").strip()
    password = str(data.get("password") or "")

    if not username:
        return _error("用户名不能为空", 400)
    if not password:
        return _error("密码不能为空", 400)
    if username_exists(username):
        return _error("用户名已存在，请更换一个用户名", 409)

    try:
        user_id = create_user(username, password)
    except ValueError as exc:
        return _error(str(exc), 400)

    return _success({"id": user_id, "username": username}, 201)


@api_bp.post("/login")
def login():
    data = _get_json_data()
    if data is None:
        return _error("请求体必须是 JSON 对象", 400)

    username = str(data.get("username") or "").strip()
    password = str(data.get("password") or "")

    if not username or not password:
        return _error("用户名和密码不能为空", 400)

    user = verify_user(username, password)
    if user is None:
        return _error("用户名或密码错误", 401)

    session.clear()
    session["user_id"] = user.id
    session["username"] = user.username
    return _success(_serialize_user(user))


@api_bp.post("/logout")
def logout():
    session.clear()
    return _success(None)


@api_bp.get("/me")
@api_login_required
def me(current_user):
    return _success(_serialize_user(current_user))


@api_bp.get("/profile")
@api_login_required
def profile(current_user):
    stats = get_stats_overview(current_user.id)
    recommendations = get_today_recommendations(current_user.id, limit=20)
    favorites = list_favorite_mistakes(current_user.id, limit=5)
    image_map = list_mistake_images_map([mistake.id for mistake in favorites], current_user.id)

    return _success(
        {
            "user": _serialize_user(current_user),
            "stats": {
                **stats,
                "streak_days": get_learning_streak_days(current_user.id),
                "today_task_count": len(recommendations),
            },
            "favorite_mistakes": [
                _serialize_mistake(mistake, image_map.get(mistake.id, []))
                for mistake in favorites
            ],
        }
    )


@api_bp.get("/notebooks")
@api_login_required
def notebook_list(current_user):
    notebooks = list_notebooks(current_user.id)
    return _success([_serialize_notebook(notebook) for notebook in notebooks])


@api_bp.post("/notebooks")
@api_login_required
def create_notebook(current_user):
    data = _get_json_data()
    if data is None:
        return _error("请求体必须是 JSON 对象", 400)

    name = str(data.get("name") or "").strip()
    if not name:
        return _error("错题本名称不能为空", 400)

    notebook_id = create_notebook_service(name, current_user.id)
    notebook = get_notebook_by_id(notebook_id, current_user.id)
    if notebook is None:
        return _error("创建错题本失败", 500)
    return _success(_serialize_notebook(notebook), 201)


@api_bp.put("/notebooks/<int:notebook_id>")
@api_login_required
def update_notebook(current_user, notebook_id: int):
    notebook = get_notebook_by_id(notebook_id, current_user.id)
    if notebook is None:
        return _error("错题本不存在或无权访问", 404)

    data = _get_json_data()
    if data is None:
        return _error("请求体必须是 JSON 对象", 400)

    name = str(data.get("name") or "").strip()
    if not name:
        return _error("错题本名称不能为空", 400)

    if not update_notebook_service(notebook_id, current_user.id, name):
        return _error("错题本不存在或无权访问", 404)

    updated = get_notebook_by_id(notebook_id, current_user.id)
    if updated is None:
        return _error("修改错题本失败", 500)
    return _success(_serialize_notebook(updated))


@api_bp.delete("/notebooks/<int:notebook_id>")
@api_login_required
def delete_notebook(current_user, notebook_id: int):
    notebook = get_notebook_by_id(notebook_id, current_user.id)
    if notebook is None:
        return _error("错题本不存在或无权访问", 404)

    if not delete_notebook_service(notebook_id, current_user.id):
        return _error("错题本不存在或无权访问", 404)
    return _success({"id": notebook_id})


@api_bp.get("/notebooks/<int:notebook_id>/mistakes")
@api_login_required
def mistake_list(current_user, notebook_id: int):
    notebook = get_notebook_by_id(notebook_id, current_user.id)
    if notebook is None:
        return _error("错题本不存在或无权访问", 404)

    keyword = request.args.get("keyword", "").strip()
    sort = request.args.get("sort", "newest").strip() or "newest"
    if sort not in MISTAKE_SORTS:
        return _error("不支持的排序方式", 400)

    min_forgetting, parse_error = _parse_min_forgetting(request.args.get("min_forgetting"))
    if parse_error:
        return _error(parse_error, 400)

    mistakes = list_mistakes_by_notebook(
        notebook_id,
        current_user.id,
        keyword=keyword,
        sort=sort,
        min_forgetting=min_forgetting,
    )
    image_map = list_mistake_images_map([mistake.id for mistake in mistakes], current_user.id)
    return _success([
        _serialize_mistake(mistake, image_map.get(mistake.id, []))
        for mistake in mistakes
    ])


@api_bp.post("/notebooks/<int:notebook_id>/mistakes")
@api_login_required
def create_mistake(current_user, notebook_id: int):
    notebook = get_notebook_by_id(notebook_id, current_user.id)
    if notebook is None:
        return _error("错题本不存在或无权访问", 404)

    data = _get_json_data()
    if data is None:
        return _error("请求体必须是 JSON 对象", 400)

    title = _get_text_field(data, "title", "question")
    content = _get_text_field(data, "content", "answer")
    image_path = _get_text_field(data, "image_path") or None
    subject = _get_text_field(data, "subject")
    chapter = _get_text_field(data, "chapter")
    knowledge_point = _get_text_field(data, "knowledge_point", "knowledgePoint")
    error_tags = _get_text_field(data, "error_tags", "errorTags")
    difficulty = _get_text_field(data, "difficulty") or "normal"

    if not title:
        return _error("题目内容不能为空", 400)
    if not content:
        return _error("正确答案或解析不能为空", 400)

    try:
        mistake_id = create_mistake_service(
            notebook_id=notebook_id,
            user_id=current_user.id,
            title=title,
            content=content,
            image_path=image_path,
            subject=subject,
            chapter=chapter,
            knowledge_point=knowledge_point,
            error_tags=error_tags,
            difficulty=difficulty,
        )
    except ValueError as exc:
        return _error(str(exc), 403)

    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("创建错题失败", 500)
    return _success(_serialize_mistake(mistake, list_mistake_images(mistake.id, current_user.id)), 201)


@api_bp.get("/mistakes/<int:mistake_id>")
@api_login_required
def mistake_detail(current_user, mistake_id: int):
    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("错题不存在或无权访问", 404)
    return _success(_serialize_mistake(mistake, list_mistake_images(mistake_id, current_user.id)))


@api_bp.get("/mistakes/<int:mistake_id>/ai-analysis")
@api_login_required
def mistake_ai_analysis(current_user, mistake_id: int):
    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("错题不存在或无权访问", 404)

    try:
        forgetting_probability = _calculate_forgetting_probability(mistake)
    except Exception as exc:
        current_app.logger.warning("Failed to calculate forgetting probability: %s", exc)
        forgetting_probability = 0.0

    analysis = generate_rule_based_ai_analysis(mistake, forgetting_probability)
    return _success(
        {
            "mistake_id": mistake.id,
            **analysis,
        }
    )


@api_bp.put("/mistakes/<int:mistake_id>")
@api_login_required
def update_mistake(current_user, mistake_id: int):
    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("错题不存在或无权访问", 404)

    data = _get_json_data()
    if data is None:
        return _error("请求体必须是 JSON 对象", 400)

    title_input = _get_optional_text_field(data, "title", "question")
    content_input = _get_optional_text_field(data, "content", "answer")
    subject_input = _get_optional_text_field(data, "subject")
    chapter_input = _get_optional_text_field(data, "chapter")
    knowledge_point_input = _get_optional_text_field(data, "knowledge_point", "knowledgePoint")
    error_tags_input = _get_optional_text_field(data, "error_tags", "errorTags")
    difficulty_input = _get_optional_text_field(data, "difficulty")
    if (
        title_input is None
        and content_input is None
        and subject_input is None
        and chapter_input is None
        and knowledge_point_input is None
        and error_tags_input is None
        and difficulty_input is None
    ):
        return _error("请至少提供一个要修改的字段", 400)

    title = mistake.title if title_input is None else title_input
    content = mistake.content if content_input is None else content_input

    if not title:
        return _error("题目内容不能为空", 400)
    if not content:
        return _error("正确答案或解析不能为空", 400)

    if not update_mistake_service(
        mistake_id,
        current_user.id,
        title,
        content,
        subject=subject_input,
        chapter=chapter_input,
        knowledge_point=knowledge_point_input,
        error_tags=error_tags_input,
        difficulty=difficulty_input,
    ):
        return _error("错题不存在或无权访问", 404)

    updated = get_mistake_by_id(mistake_id, current_user.id)
    if updated is None:
        return _error("修改错题失败", 500)
    return _success(_serialize_mistake(updated, list_mistake_images(mistake_id, current_user.id)))


@api_bp.delete("/mistakes/<int:mistake_id>")
@api_login_required
def delete_mistake(current_user, mistake_id: int):
    if not delete_mistake_service(mistake_id, current_user.id):
        return _error("错题不存在或无权访问", 404)
    return _success({"id": mistake_id})


@api_bp.get("/favorites")
@api_login_required
def favorite_mistake_list(current_user):
    favorites = list_favorite_mistakes(current_user.id)
    image_map = list_mistake_images_map([mistake.id for mistake in favorites], current_user.id)
    return _success([
        _serialize_mistake(mistake, image_map.get(mistake.id, []))
        for mistake in favorites
    ])


@api_bp.route("/mistakes/<int:mistake_id>/favorite", methods=["POST", "PUT", "DELETE"])
@api_login_required
def favorite_mistake(current_user, mistake_id: int):
    if request.method == "DELETE":
        is_favorite = False
    else:
        data = _get_json_data() or {}
        is_favorite = _parse_bool(
            data.get("is_favorite", data.get("isFavorite", data.get("favorite"))),
            True,
        )

    if not set_mistake_favorite(mistake_id, current_user.id, is_favorite):
        return _error("错题不存在或无权访问", 404)

    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("错题不存在或无权访问", 404)
    return _success(_serialize_mistake(mistake, list_mistake_images(mistake_id, current_user.id)))


@api_bp.post("/mistakes/<int:mistake_id>/image")
@api_login_required
def upload_mistake_image(current_user, mistake_id: int):
    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("错题不存在或无权访问", 404)

    uploaded_files = _uploaded_image_files()
    if not uploaded_files:
        return _error("请上传图片文件", 400)

    try:
        _validate_uploaded_image_files(uploaded_files)
    except ValueError as exc:
        return _error(str(exc), 400)

    uploaded_images = []
    for uploaded_file in uploaded_files:
        image_path = _save_uploaded_image(uploaded_file)
        image_id = update_mistake_image(mistake_id, current_user.id, image_path)
        if not image_id:
            return _error("错题不存在或无权访问", 404)
        uploaded_images.extend(list_mistake_images(mistake_id, current_user.id)[-1:])

    all_images = list_mistake_images(mistake_id, current_user.id)
    first_image = uploaded_images[0] if uploaded_images else None
    return _success(
        {
            "mistake_id": mistake_id,
            "image_path": first_image["image_path"] if first_image else None,
            "image_url": _image_url(first_image["image_path"]) if first_image else None,
            "images": [_serialize_image(image) for image in all_images],
            "uploaded_images": [_serialize_image(image) for image in uploaded_images],
        }
    )


@api_bp.delete("/mistake-images/<int:image_id>")
@api_login_required
def delete_mistake_image(current_user, image_id: int):
    if not delete_mistake_image_service(image_id, current_user.id):
        return _error("图片不存在或无权访问", 404)
    return _success({"id": image_id})


@api_bp.get("/review/recommendations")
@api_login_required
def review_recommendations(current_user):
    raw_limit = request.args.get("limit", "10")
    try:
        limit = int(raw_limit)
    except (TypeError, ValueError):
        return _error("limit 必须是正整数", 400)

    if limit <= 0:
        return _error("limit 必须是正整数", 400)

    limit = min(limit, 100)
    recommendations = get_today_recommendations(current_user.id, limit=limit)
    return _success([_serialize_recommendation(item) for item in recommendations])


@api_bp.get("/stats/overview")
@api_login_required
def stats_overview(current_user):
    return _success(get_stats_overview(current_user.id))


@api_bp.post("/mistakes/<int:mistake_id>/review")
@api_login_required
def review_mistake_feedback(current_user, mistake_id: int):
    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("错题不存在或无权访问", 404)

    data = _get_json_data()
    if data is None:
        return _error("请求体必须是 JSON 对象", 400)

    result = str(data.get("result") or "").strip().lower()
    result_map = {
        "remembered": "correct",
        "forgot": "wrong",
    }
    if result not in result_map:
        return _error("result 只能是 remembered 或 forgot", 400)

    if not record_review_feedback(mistake_id, current_user.id, result=result_map[result]):
        return _error("错题不存在或无权访问", 404)

    updated = get_mistake_by_id(mistake_id, current_user.id)
    if updated is None:
        return _error("复习记录保存失败", 500)

    return _success(
        {
            "mistake_id": updated.id,
            "review_count": updated.review_count,
            "mistake_count": updated.error_count,
            "error_count": updated.error_count,
            "forgetting_probability": _round_probability(
                _safe_calculate_forgetting_probability(updated)
            ),
            "last_reviewed_at": _format_datetime(updated.last_review_time),
        }
    )


@api_bp.get("/mistakes/<int:mistake_id>/forgetting")
@api_login_required
def mistake_forgetting(current_user, mistake_id: int):
    mistake = get_mistake_by_id(mistake_id, current_user.id)
    if mistake is None:
        return _error("错题不存在或无权访问", 404)

    return _success(_serialize_forgetting(mistake))


@api_bp.get("/notebooks/<int:notebook_id>/mastery")
@api_login_required
def notebook_mastery(current_user, notebook_id: int):
    notebook = get_notebook_by_id(notebook_id, current_user.id)
    if notebook is None:
        return _error("错题本不存在或无权访问", 404)

    mistakes = list_mistakes_by_notebook(notebook_id, current_user.id)
    probabilities = [_safe_calculate_forgetting_probability(mistake) for mistake in mistakes]
    average_probability = sum(probabilities) / len(probabilities) if probabilities else 0.0
    mastery = max(0, min(100, int(round(100 - average_probability * 100))))

    return _success(
        {
            "notebook_id": notebook.id,
            "mastery": mastery,
            "mistake_count": len(mistakes),
            "average_forgetting_probability": _round_probability(average_probability),
        }
    )
