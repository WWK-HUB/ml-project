from flask import Blueprint, render_template, session

from backend.services.recommend_service import get_today_recommendations


main_bp = Blueprint("main", __name__)


@main_bp.get("/")
def hello():
    user_id = session.get("user_id")
    recommendations = get_today_recommendations(user_id=user_id, limit=5) if user_id else []
    return render_template("home.html", recommendations=recommendations)
