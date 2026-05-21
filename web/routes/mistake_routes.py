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
    get_mastery_label,
    get_priority_label,
)
from backend.services.memory_service import calculate_forgetting_probability
from backend.services.mistake_service import (
    create_mistake,
    create_notebook,
    get_latest_review_result,
    get_mistake_by_id,
    get_notebook_by_id,
    list_mistakes_by_notebook,
    list_notebooks,
    list_review_history_by_mistake,
    mark_mistake_reviewed,
    record_review_feedback,
)


mistake_bp = Blueprint("mistake", __name__)
ALLOWED_IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".gif", ".webp"}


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
        "forgetting_probability": int(round(forgetting_probability * 100)),
        "mastery_score": mastery_score,
        "mastery_label": get_mastery_label(mastery_score),
        "priority_score": priority_score,
        "priority_label": get_priority_label(priority_score),
        "latest_review_result": latest_review_result,
    }


@mistake_bp.route("/notebooks", methods=["GET"])
@login_required
def notebook_list():
    notebooks = list_notebooks(_current_user_id())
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


@mistake_bp.route("/notebooks/<int:notebook_id>/mistakes", methods=["GET"])
@login_required
def mistake_list(notebook_id: int):
    user_id = _current_user_id()
    notebook = get_notebook_by_id(notebook_id, user_id)
    if notebook is None:
        abort(404)

    mistakes = list_mistakes_by_notebook(notebook_id, user_id)

    enriched = []
    for mistake in mistakes:
        latest_review_result = get_latest_review_result(mistake.id, user_id)
        metrics = _build_mistake_metrics(mistake, latest_review_result)
        enriched.append(
            {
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
        )

    return render_template(
        "mistakes.html",
        notebook=notebook,
        notebook_id=notebook_id,
        mistakes=enriched,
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

    return render_template(
        "mistake_detail.html",
        mistake=mistake,
        review_histories=review_histories,
        **metrics,
    )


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
