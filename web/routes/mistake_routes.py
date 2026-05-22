from pathlib import Path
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
    delete_notebook,
    get_latest_review_result,
    get_mistake_by_id,
    get_notebook_by_id,
    get_stats_overview,
    list_mistakes_by_notebook,
    list_notebooks,
    list_review_history_by_mistake,
    mark_mistake_reviewed,
    record_review_feedback,
    update_mistake,
    update_mistake_image,
    update_notebook,
)
from backend.services.recommend_service import get_today_recommendations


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


def _safe_next_url(default_url: str) -> str:
    next_url = (request.form.get("next") or request.args.get("next") or "").strip()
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
    forgetting_probability = calculate_forgetting_probability(
        last_review_time=mistake.last_review_time,
        review_count=mistake.review_count,
        created_at=mistake.created_at,
    )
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
        "created_at": mistake.created_at,
        "error_count": mistake.error_count,
        "review_count": mistake.review_count,
        "last_review_time": mistake.last_review_time,
        **metrics,
    }


def _notebook_mastery(notebook, user_id: int) -> dict:
    mistakes = list_mistakes_by_notebook(notebook.id, user_id)
    probabilities = [
        calculate_forgetting_probability(
            last_review_time=mistake.last_review_time,
            review_count=mistake.review_count,
            created_at=mistake.created_at,
        )
        for mistake in mistakes
    ]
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
    ai_analysis = generate_rule_based_ai_analysis(
        mistake,
        metrics["forgetting_probability_raw"],
    )

    return render_template(
        "mistake_detail.html",
        mistake=mistake,
        review_histories=review_histories,
        ai_analysis=ai_analysis,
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
    if request.method == "POST":
        title = (request.form.get("title") or "").strip()
        content = (request.form.get("content") or "").strip()

        if not title:
            error = "标题不能为空"
        elif not content:
            error = "详细内容不能为空"
        elif not update_mistake(mistake_id, user_id, title, content):
            abort(404)
        else:
            flash("错题已更新", "success")
            return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))

    return render_template("mistake_edit.html", mistake=mistake, title=title, content=content, error=error)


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


@mistake_bp.route("/mistakes/<int:mistake_id>/image", methods=["POST"])
@login_required
def upload_mistake_image(mistake_id: int):
    user_id = _current_user_id()
    mistake = get_mistake_by_id(mistake_id, user_id)
    if mistake is None:
        abort(404)

    uploaded_file = request.files.get("image")
    if uploaded_file is None or not uploaded_file.filename:
        flash("请选择要上传的图片", "info")
        return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))

    try:
        image_path = _save_uploaded_image(uploaded_file)
    except ValueError as exc:
        flash(str(exc), "info")
        return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))

    if not update_mistake_image(mistake_id, user_id, image_path):
        abort(404)

    flash("图片已上传", "success")
    return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))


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

    if request.method == "POST":
        title = (request.form.get("title") or "").strip()
        content = (request.form.get("content") or "").strip()
        uploaded_file = request.files.get("image")
        image_path = None

        if not title:
            error = "标题不能为空"
        elif not content:
            error = "详细内容不能为空"
        else:
            if uploaded_file and uploaded_file.filename:
                try:
                    image_path = _save_uploaded_image(uploaded_file)
                except ValueError as exc:
                    error = str(exc)

        if error is None:
            try:
                create_mistake(notebook_id, user_id, title, content, image_path=image_path)
            except ValueError:
                abort(403)
            return redirect(url_for("mistake.mistake_list", notebook_id=notebook_id))

    return render_template(
        "mistake_new.html",
        notebook_id=notebook_id,
        error=error,
        title=title,
        content=content,
    )


@mistake_bp.route("/review/recommendations", methods=["GET"])
@login_required
def review_recommendations():
    recommendations = get_today_recommendations(_current_user_id(), limit=10)
    return render_template("review_recommendations.html", recommendations=recommendations)


@mistake_bp.route("/stats", methods=["GET"])
@login_required
def stats_overview():
    stats = get_stats_overview(_current_user_id())
    return render_template("stats_overview.html", stats=stats)
