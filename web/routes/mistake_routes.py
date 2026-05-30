from pathlib import Path
from urllib.parse import urlparse
from uuid import uuid4

from flask import (
    Blueprint,
    abort,
    current_app,
    flash,
    redirect,
    render_template,
    request,
    session,
    url_for,
)
from werkzeug.utils import secure_filename

from web.routes.auth_routes import login_required
from backend.services.analysis_service import (
    calculate_mastery_score,
    calculate_priority_score,
    generate_rule_based_ai_analysis,
    get_mastery_label,
    get_priority_label,
)
from backend.services.memory_service import calculate_forgetting_probability
from backend.services.mistake_service import (
    MISTAKE_SORTS,
    create_mistake,
    create_notebook,
    delete_mistake,
    delete_mistake_image,
    delete_notebook,
    get_difficulty_label,
    get_learning_streak_days,
    get_latest_review_result,
    get_mistake_by_id,
    get_notebook_by_id,
    get_stats_overview,
    list_favorite_mistakes,
    list_mistake_images,
    list_mistakes_by_notebook,
    list_notebooks,
    list_review_history_by_mistake,
    mark_mistake_reviewed,
    record_review_feedback,
    set_mistake_favorite,
    update_mistake,
    update_mistake_image,
    update_notebook,
)
from backend.services.recommend_service import get_today_recommendations
from backend.services.user_service import get_user_by_id


mistake_bp = Blueprint("mistake", __name__)
ALLOWED_IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".gif", ".webp"}
MISTAKE_SORT_OPTIONS = [
    ("newest", "最新创建"),
    ("oldest", "最早创建"),
    ("forgetting_desc", "遗忘概率最高"),
    ("mistake_desc", "错误次数最多"),
    ("review_asc", "复习次数最少"),
]
FORGETTING_FILTER_OPTIONS = [
    ("", "全部遗忘概率"),
    ("0.5", "遗忘概率 ≥ 50%"),
    ("0.7", "遗忘概率 ≥ 70%"),
    ("0.9", "遗忘概率 ≥ 90%"),
]
DIFFICULTY_OPTIONS = [
    ("easy", "简单"),
    ("normal", "一般"),
    ("hard", "困难"),
]


def _current_user_id() -> int:
    return int(session["user_id"])


def _save_uploaded_image(uploaded_file) -> str:
    original_name = secure_filename(uploaded_file.filename or "")
    extension = Path(original_name).suffix.lower()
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
        original_name = secure_filename(uploaded_file.filename or "")
        extension = Path(original_name).suffix.lower()
        if extension not in ALLOWED_IMAGE_EXTENSIONS:
            raise ValueError("仅支持 png、jpg、jpeg、gif、webp 图片格式")


def _safe_next_url(default_url: str) -> str:
    next_url = (request.form.get("next") or request.args.get("next") or "").strip()
    if not next_url or next_url.startswith("//"):
        return default_url

    parsed = urlparse(next_url)
    if parsed.scheme or parsed.netloc:
        return default_url

    if next_url.startswith("/"):
        return next_url
    return default_url


def _parse_min_forgetting(raw_value: str | None) -> tuple[float | None, str, str | None]:
    value = (raw_value or "").strip()
    if not value:
        return None, "", None

    try:
        parsed = float(value)
    except ValueError:
        return None, "", "遗忘概率筛选值必须是数字"

    if parsed < 0:
        return None, "", "遗忘概率筛选值不能小于 0"
    if parsed > 1:
        if parsed <= 100:
            parsed = parsed / 100.0
        else:
            return None, "", "遗忘概率筛选值不能大于 100"

    return parsed, value, None


def _build_mistake_metrics(mistake, latest_review_result: str | None) -> dict:
    try:
        forgetting_probability = calculate_forgetting_probability(
            last_review_time=mistake.last_review_time,
            review_count=mistake.review_count,
            created_at=mistake.created_at,
        )
    except Exception as exc:
        current_app.logger.warning("Failed to calculate forgetting probability: %s", exc)
        forgetting_probability = 0.0
    analysis_input = {
        "review_count": mistake.review_count,
        "error_count": mistake.error_count,
        "forgetting_probability": forgetting_probability,
        "latest_review_result": latest_review_result,
    }
    mastery_score = calculate_mastery_score(analysis_input)
    priority_score = calculate_priority_score(
        {
            **analysis_input,
            "mastery_score": mastery_score,
        }
    )
    return {
        "forgetting_probability_raw": forgetting_probability,
        "forgetting_probability": int(round(forgetting_probability * 100)),
        "mastery_score": mastery_score,
        "mastery_label": get_mastery_label(mastery_score),
        "priority_score": priority_score,
        "priority_label": get_priority_label(priority_score),
        "latest_review_result": latest_review_result,
    }


def _enrich_mistake(mistake, user_id: int) -> dict:
    latest_review_result = get_latest_review_result(mistake.id, user_id)
    metrics = _build_mistake_metrics(mistake, latest_review_result)
    return {
        "id": mistake.id,
        "notebook_id": mistake.notebook_id,
        "title": mistake.title,
        "content": mistake.content,
        "image_path": mistake.image_path,
        "images": list_mistake_images(mistake.id, user_id),
        "chapter": mistake.chapter,
        "knowledge_point": mistake.knowledge_point,
        "error_tags": mistake.error_tags,
        "difficulty": mistake.difficulty,
        "difficulty_label": get_difficulty_label(mistake.difficulty),
        "created_at": mistake.created_at,
        "error_count": mistake.error_count,
        "review_count": mistake.review_count,
        "last_review_time": mistake.last_review_time,
        "is_favorite": mistake.is_favorite,
        **metrics,
    }


def _notebook_mastery(notebook, user_id: int) -> dict:
    mistakes = list_mistakes_by_notebook(notebook.id, user_id)
    probabilities = []
    for mistake in mistakes:
        try:
            probabilities.append(
                calculate_forgetting_probability(
                    last_review_time=mistake.last_review_time,
                    review_count=mistake.review_count,
                    created_at=mistake.created_at,
                )
            )
        except Exception as exc:
            current_app.logger.warning("Failed to calculate forgetting probability: %s", exc)
            probabilities.append(0.0)
    average_probability = sum(probabilities) / len(probabilities) if probabilities else 0.0
    mastery = max(0, min(100, int(round(100 - average_probability * 100))))
    return {
        "mistake_count": len(mistakes),
        "mastery": mastery,
        "average_forgetting_probability": int(round(average_probability * 100)),
    }


@mistake_bp.route("/notebooks", methods=["GET"])
@login_required
def notebook_list():
    user_id = _current_user_id()
    notebooks = [
        {
            "id": notebook.id,
            "name": notebook.name,
            **_notebook_mastery(notebook, user_id),
        }
        for notebook in list_notebooks(user_id)
    ]
    return render_template("notebooks.html", notebooks=notebooks)


@mistake_bp.route("/profile", methods=["GET"])
@login_required
def profile():
    user_id = _current_user_id()
    user = get_user_by_id(user_id)
    stats = get_stats_overview(user_id)
    recommendations = get_today_recommendations(user_id, limit=20)
    favorite_mistakes = [
        _enrich_mistake(mistake, user_id)
        for mistake in list_favorite_mistakes(user_id, limit=6)
    ]
    profile_stats = {
        **stats,
        "streak_days": get_learning_streak_days(user_id),
        "today_task_count": len(recommendations),
    }
    return render_template(
        "profile.html",
        user=user,
        stats=profile_stats,
        favorite_mistakes=favorite_mistakes,
    )


@mistake_bp.route("/favorites", methods=["GET"])
@login_required
def favorite_mistakes():
    user_id = _current_user_id()
    mistakes = [
        _enrich_mistake(mistake, user_id)
        for mistake in list_favorite_mistakes(user_id)
    ]
    return render_template("favorites.html", mistakes=mistakes)


@mistake_bp.route("/notebooks/new", methods=["GET", "POST"])
@login_required
def new_notebook():
    error = None
    if request.method == "POST":
        name = (request.form.get("name") or "").strip()
        if not name:
            error = "名称不能为空"
        else:
            nb_id = create_notebook(name, _current_user_id())
            return redirect(url_for("mistake.mistake_list", notebook_id=nb_id))

    return render_template("notebook_new.html", error=error)


@mistake_bp.route("/notebooks/<int:notebook_id>/edit", methods=["GET", "POST"])
@login_required
def edit_notebook(notebook_id: int):
    user_id = _current_user_id()
    notebook = get_notebook_by_id(notebook_id, user_id)
    if notebook is None:
        abort(404)

    error = None
    name = notebook.name
    if request.method == "POST":
        name = (request.form.get("name") or "").strip()
        if not name:
            error = "名称不能为空"
        elif not update_notebook(notebook_id, user_id, name):
            abort(404)
        else:
            flash("错题本已更新", "success")
            return redirect(url_for("mistake.notebook_list"))

    return render_template("notebook_edit.html", notebook=notebook, name=name, error=error)


@mistake_bp.route("/notebooks/<int:notebook_id>/delete", methods=["POST"])
@login_required
def delete_notebook_route(notebook_id: int):
    if get_notebook_by_id(notebook_id, _current_user_id()) is None:
        abort(404)

    if not delete_notebook(notebook_id, _current_user_id()):
        abort(404)

    flash("错题本已删除，其中的错题也已同步删除。", "success")
    return redirect(url_for("mistake.notebook_list"))


@mistake_bp.route("/notebooks/<int:notebook_id>/mistakes", methods=["GET"])
@login_required
def mistake_list(notebook_id: int):
    user_id = _current_user_id()
    notebook = get_notebook_by_id(notebook_id, user_id)
    if notebook is None:
        abort(404)

    keyword = (request.args.get("keyword") or "").strip()
    sort = (request.args.get("sort") or "newest").strip()
    if sort not in MISTAKE_SORTS:
        flash("不支持的排序方式，已按最新创建显示。", "info")
        sort = "newest"

    min_forgetting, min_forgetting_value, filter_error = _parse_min_forgetting(
        request.args.get("min_forgetting")
    )
    if filter_error:
        flash(filter_error, "info")

    mistakes = list_mistakes_by_notebook(
        notebook_id,
        user_id,
        keyword=keyword,
        sort=sort,
        min_forgetting=min_forgetting if filter_error is None else None,
    )
    enriched = [_enrich_mistake(mistake, user_id) for mistake in mistakes]

    return render_template(
        "mistakes.html",
        notebook=notebook,
        notebook_id=notebook_id,
        mistakes=enriched,
        keyword=keyword,
        sort=sort,
        min_forgetting=min_forgetting_value,
        sort_options=MISTAKE_SORT_OPTIONS,
        forgetting_filter_options=FORGETTING_FILTER_OPTIONS,
        has_filters=bool(keyword or sort != "newest" or min_forgetting_value),
    )


@mistake_bp.route("/mistakes/<int:mistake_id>", methods=["GET"])
@login_required
def mistake_detail(mistake_id: int):
    user_id = _current_user_id()
    mistake = get_mistake_by_id(mistake_id, user_id)
    if mistake is None:
        abort(404)

    latest_review_result = get_latest_review_result(mistake_id, user_id)
    metrics = _build_mistake_metrics(mistake, latest_review_result)
    review_histories = list_review_history_by_mistake(mistake_id, user_id)
    images = list_mistake_images(mistake_id, user_id)
    ai_analysis = generate_rule_based_ai_analysis(
        mistake,
        metrics["forgetting_probability_raw"],
    )

    return render_template(
        "mistake_detail.html",
        mistake=mistake,
        images=images,
        review_histories=review_histories,
        ai_analysis=ai_analysis,
        difficulty_label=get_difficulty_label(mistake.difficulty),
        **metrics,
    )


@mistake_bp.route("/mistakes/<int:mistake_id>/edit", methods=["GET", "POST"])
@login_required
def edit_mistake(mistake_id: int):
    user_id = _current_user_id()
    mistake = get_mistake_by_id(mistake_id, user_id)
    if mistake is None:
        abort(404)

    error = None
    title = mistake.title
    content = mistake.content
    chapter = mistake.chapter
    knowledge_point = mistake.knowledge_point
    error_tags = mistake.error_tags
    difficulty = mistake.difficulty
    if request.method == "POST":
        title = (request.form.get("title") or "").strip()
        content = (request.form.get("content") or "").strip()
        chapter = (request.form.get("chapter") or "").strip()
        knowledge_point = (request.form.get("knowledge_point") or "").strip()
        error_tags = (request.form.get("error_tags") or "").strip()
        difficulty = (request.form.get("difficulty") or "normal").strip()

        if not title:
            error = "标题不能为空"
        elif not content:
            error = "详细内容不能为空"
        elif not update_mistake(
            mistake_id,
            user_id,
            title,
            content,
            chapter=chapter,
            knowledge_point=knowledge_point,
            error_tags=error_tags,
            difficulty=difficulty,
        ):
            abort(404)
        else:
            flash("错题已更新", "success")
            return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))

    return render_template(
        "mistake_edit.html",
        mistake=mistake,
        title=title,
        content=content,
        chapter=chapter,
        knowledge_point=knowledge_point,
        error_tags=error_tags,
        difficulty=difficulty,
        difficulty_options=DIFFICULTY_OPTIONS,
        error=error,
    )


@mistake_bp.route("/mistakes/<int:mistake_id>/delete", methods=["POST"])
@login_required
def delete_mistake_route(mistake_id: int):
    user_id = _current_user_id()
    mistake = get_mistake_by_id(mistake_id, user_id)
    if mistake is None:
        abort(404)

    notebook_id = mistake.notebook_id
    if not delete_mistake(mistake_id, user_id):
        abort(404)

    flash("错题已删除", "success")
    return redirect(url_for("mistake.mistake_list", notebook_id=notebook_id))


@mistake_bp.route("/mistakes/<int:mistake_id>/favorite", methods=["POST"])
@login_required
def favorite_mistake_route(mistake_id: int):
    user_id = _current_user_id()
    mistake = get_mistake_by_id(mistake_id, user_id)
    if mistake is None:
        abort(404)

    action = (request.form.get("action") or "").strip().lower()
    is_favorite = action != "remove"
    if not set_mistake_favorite(mistake_id, user_id, is_favorite):
        abort(404)

    flash("已加入重点题" if is_favorite else "已取消重点题", "success")
    return redirect(_safe_next_url(url_for("mistake.mistake_detail", mistake_id=mistake_id)))


@mistake_bp.route("/mistakes/<int:mistake_id>/image", methods=["POST"])
@login_required
def upload_mistake_image(mistake_id: int):
    user_id = _current_user_id()
    mistake = get_mistake_by_id(mistake_id, user_id)
    if mistake is None:
        abort(404)

    uploaded_files = _uploaded_image_files()
    if not uploaded_files:
        flash("请选择要上传的图片", "info")
        return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))

    try:
        _validate_uploaded_image_files(uploaded_files)
    except ValueError as exc:
        flash(str(exc), "info")
        return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))

    uploaded_count = 0
    for uploaded_file in uploaded_files:
        image_path = _save_uploaded_image(uploaded_file)
        if not update_mistake_image(mistake_id, user_id, image_path):
            abort(404)
        uploaded_count += 1

    flash(f"已上传 {uploaded_count} 张图片", "success")
    return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))


@mistake_bp.route("/mistake-images/<int:image_id>/delete", methods=["POST"])
@login_required
def delete_mistake_image_route(image_id: int):
    next_url = _safe_next_url(url_for("mistake.notebook_list"))
    if not delete_mistake_image(image_id, _current_user_id()):
        abort(404)

    flash("图片已删除", "success")
    return redirect(next_url)


@mistake_bp.route("/mistakes/<int:mistake_id>/feedback", methods=["POST"])
@login_required
def review_feedback(mistake_id: int):
    feedback = (request.form.get("feedback") or "").strip().lower()
    if feedback not in {"correct", "wrong"}:
        abort(400)

    if not record_review_feedback(mistake_id, _current_user_id(), result=feedback):
        abort(404)

    if feedback == "correct":
        flash("已记录本次复习结果：这次做对了。", "success")
    else:
        flash("已记录本次复习结果：这次又做错了。", "info")

    return redirect(_safe_next_url(url_for("mistake.mistake_detail", mistake_id=mistake_id)))


@mistake_bp.route("/mistakes/<int:mistake_id>/review", methods=["POST"])
@login_required
def review_mistake(mistake_id: int):
    if not mark_mistake_reviewed(mistake_id, _current_user_id()):
        abort(404)

    flash("已标记为已复习。", "success")
    return redirect(_safe_next_url(url_for("mistake.mistake_detail", mistake_id=mistake_id)))


@mistake_bp.route("/notebooks/<int:notebook_id>/mistakes/new", methods=["GET", "POST"])
@login_required
def new_mistake(notebook_id: int):
    user_id = _current_user_id()
    notebook = get_notebook_by_id(notebook_id, user_id)
    if notebook is None:
        abort(404)

    error = None
    title = ""
    content = ""
    chapter = ""
    knowledge_point = ""
    error_tags = ""
    difficulty = "normal"

    if request.method == "POST":
        title = (request.form.get("title") or "").strip()
        content = (request.form.get("content") or "").strip()
        chapter = (request.form.get("chapter") or "").strip()
        knowledge_point = (request.form.get("knowledge_point") or "").strip()
        error_tags = (request.form.get("error_tags") or "").strip()
        difficulty = (request.form.get("difficulty") or "normal").strip()
        uploaded_files = _uploaded_image_files()
        image_paths = []

        if not title:
            error = "标题不能为空"
        elif not content:
            error = "详细内容不能为空"
        else:
            try:
                _validate_uploaded_image_files(uploaded_files)
            except ValueError as exc:
                error = str(exc)
            else:
                for uploaded_file in uploaded_files:
                    image_paths.append(_save_uploaded_image(uploaded_file))

        if error is None:
            try:
                mistake_id = create_mistake(
                    notebook_id,
                    user_id,
                    title,
                    content,
                    image_path=image_paths[0] if image_paths else None,
                    chapter=chapter,
                    knowledge_point=knowledge_point,
                    error_tags=error_tags,
                    difficulty=difficulty,
                )
            except ValueError:
                abort(403)

            for image_path in image_paths[1:]:
                update_mistake_image(mistake_id, user_id, image_path)

            return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))

    return render_template(
        "mistake_new.html",
        notebook_id=notebook_id,
        error=error,
        title=title,
        content=content,
        chapter=chapter,
        knowledge_point=knowledge_point,
        error_tags=error_tags,
        difficulty=difficulty,
        difficulty_options=DIFFICULTY_OPTIONS,
    )


@mistake_bp.route("/review/recommendations", methods=["GET"])
@login_required
def review_recommendations():
    recommendations = get_today_recommendations(_current_user_id(), limit=10)
    return render_template("review_recommendations.html", recommendations=recommendations)


@mistake_bp.route("/review/cards", methods=["GET"])
@login_required
def review_cards():
    recommendations = get_today_recommendations(_current_user_id(), limit=20)
    return render_template("review_cards.html", recommendations=recommendations)


@mistake_bp.route("/stats", methods=["GET"])
@login_required
def stats_overview():
    stats = get_stats_overview(_current_user_id())
    return render_template("stats_overview.html", stats=stats)
