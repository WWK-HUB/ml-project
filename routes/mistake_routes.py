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

from routes.auth_routes import login_required
from services.memory_service import calculate_forgetting_probability
from services.mistake_service import (
    create_mistake,
    create_notebook,
    get_mistake_by_id,
    get_notebook_by_id,
    list_mistakes_by_notebook,
    list_notebooks,
    mark_mistake_reviewed,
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

    upload_dir = Path(current_app.root_path) / "static" / "uploads"
    upload_dir.mkdir(parents=True, exist_ok=True)

    filename = f"{uuid4().hex}{extension}"
    saved_path = upload_dir / filename
    uploaded_file.save(saved_path)
    return f"uploads/{filename}"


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
        probability = calculate_forgetting_probability(
            last_review_time=mistake.last_review_time,
            review_count=mistake.review_count,
            created_at=mistake.created_at,
        )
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
                "forgetting_probability": int(round(probability * 100)),
            }
        )

    return render_template(
        "mistakes.html",
        notebook_id=notebook_id,
        mistakes=enriched,
    )


@mistake_bp.route("/mistakes/<int:mistake_id>", methods=["GET"])
@login_required
def mistake_detail(mistake_id: int):
    mistake = get_mistake_by_id(mistake_id, _current_user_id())
    if mistake is None:
        abort(404)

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

    return render_template(
        "mistake_detail.html",
        mistake=mistake,
        forgetting_probability=forgetting_probability,
    )


@mistake_bp.route("/mistakes/<int:mistake_id>/review", methods=["POST"])
@login_required
def review_mistake(mistake_id: int):
    if not mark_mistake_reviewed(mistake_id, _current_user_id()):
        abort(404)

    flash("已标记为复习，遗忘概率已按最新复习时间重新计算。", "success")
    return redirect(url_for("mistake.mistake_detail", mistake_id=mistake_id))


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
