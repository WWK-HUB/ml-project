from functools import wraps
from urllib.parse import urlparse

from flask import Blueprint, flash, redirect, render_template, request, session, url_for

from backend.services.user_service import create_user, username_exists, verify_user


auth_bp = Blueprint("auth", __name__)


def _get_safe_next_url() -> str:
    candidate = request.args.get("next") or request.form.get("next") or ""
    if not candidate or candidate.startswith("//"):
        return url_for("main.hello")

    parsed = urlparse(candidate)
    if parsed.netloc or parsed.scheme:
        return url_for("main.hello")

    if not candidate.startswith("/"):
        return url_for("main.hello")

    return candidate


def login_required(view_func):
    @wraps(view_func)
    def wrapped_view(*args, **kwargs):
        if session.get("user_id") is None:
            return redirect(url_for("auth.login", next=request.path))
        return view_func(*args, **kwargs)

    return wrapped_view


@auth_bp.route("/register", methods=["GET", "POST"])
def register():
    error = None
    username = ""

    if request.method == "POST":
        username = (request.form.get("username") or "").strip()
        password = request.form.get("password") or ""

        if not username:
            error = "用户名不能为空"
        elif not password:
            error = "密码不能为空"
        elif username_exists(username):
            error = "用户名已存在，请更换一个用户名"
        else:
            try:
                create_user(username, password)
            except ValueError as exc:
                error = str(exc)
            else:
                flash("注册成功，请登录", "success")
                return redirect(url_for("auth.login"))

    return render_template("register.html", error=error, username=username)


@auth_bp.route("/login", methods=["GET", "POST"])
def login():
    error = None
    username = ""
    next_url = _get_safe_next_url()

    if request.method == "POST":
        username = (request.form.get("username") or "").strip()
        password = request.form.get("password") or ""

        if not username or not password:
            error = "用户名和密码不能为空"
        else:
            user = verify_user(username, password)
            if user is None:
                error = "用户名或密码错误"
            else:
                session.clear()
                session["user_id"] = user.id
                session["username"] = user.username
                flash("登录成功", "success")
                return redirect(next_url)

    return render_template("login.html", error=error, username=username, next_url=next_url)


@auth_bp.get("/logout")
def logout():
    session.clear()
    flash("你已退出登录", "info")
    return redirect(url_for("auth.login"))
