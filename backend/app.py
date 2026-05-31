import os
import secrets

from flask import Flask, abort, request, session
from markupsafe import Markup, escape

from backend.config import (
    MAX_CONTENT_LENGTH,
    SECRET_KEY,
    SESSION_COOKIE_SECURE,
    STATIC_FOLDER,
    TEMPLATE_FOLDER,
    UPLOAD_FOLDER,
)
from backend.routes.api_routes import api_bp
from web.routes.auth_routes import auth_bp
from web.routes.main_routes import main_bp
from web.routes.mistake_routes import mistake_bp


CSRF_SESSION_KEY = "_csrf_token"

app = Flask(
    __name__,
    template_folder=str(TEMPLATE_FOLDER),
    static_folder=str(STATIC_FOLDER),
)
app.secret_key = SECRET_KEY
app.config["UPLOAD_FOLDER"] = str(UPLOAD_FOLDER)
app.config["MAX_CONTENT_LENGTH"] = MAX_CONTENT_LENGTH
app.config["SESSION_COOKIE_HTTPONLY"] = True
app.config["SESSION_COOKIE_SAMESITE"] = "Lax"
app.config["SESSION_COOKIE_SECURE"] = SESSION_COOKIE_SECURE

app.register_blueprint(auth_bp)
app.register_blueprint(main_bp)
app.register_blueprint(mistake_bp)
app.register_blueprint(api_bp)


def _csrf_token() -> str:
    token = session.get(CSRF_SESSION_KEY)
    if not token:
        token = secrets.token_urlsafe(32)
        session[CSRF_SESSION_KEY] = token
    return token


def _csrf_field() -> Markup:
    return Markup(
        '<input type="hidden" name="csrf_token" value="{}" />'.format(
            escape(_csrf_token())
        )
    )


@app.before_request
def protect_web_csrf():
    if request.method not in {"POST", "PUT", "PATCH", "DELETE"}:
        return None
    if request.path.startswith("/api/"):
        return None

    expected = session.get(CSRF_SESSION_KEY)
    provided = request.form.get("csrf_token") or request.headers.get("X-CSRFToken")
    if not expected or not provided or not secrets.compare_digest(str(expected), str(provided)):
        abort(400, description="CSRF token missing or invalid")
    return None


@app.context_processor
def inject_auth_user():
    return {
        "current_user_id": session.get("user_id"),
        "current_username": session.get("username"),
        "csrf_token": _csrf_token,
        "csrf_field": _csrf_field,
    }


if __name__ == "__main__":
    port = int(os.environ.get("PORT", "5000"))
    app.run(host="0.0.0.0", port=port, debug=False)
