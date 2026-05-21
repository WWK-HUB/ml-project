from datetime import datetime
from typing import Dict, List

from backend.services.analysis_service import (
    calculate_mastery_score,
    calculate_priority_score,
    get_mastery_label,
    get_priority_label,
)
from backend.services.memory_service import calculate_forgetting_probability
from backend.services.mistake_service import get_connection, get_latest_review_result, init_db


def get_today_recommendations(user_id: int, limit: int = 5) -> List[Dict[str, object]]:
    if not user_id or limit <= 0:
        return []

    init_db()

    conn = get_connection()
    try:
        cur = conn.cursor()
        cur.execute(
            """
            SELECT m.id,
                   m.title,
                   m.content,
                   m.image_path,
                   m.notebook_id,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time,
                   n.name AS notebook_name
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE n.user_id = ?
            """,
            (user_id,),
        )
        rows = cur.fetchall()
    finally:
        conn.close()

    recommendations: List[Dict[str, object]] = []
    for row in rows:
        created_at = datetime.fromisoformat(row["created_at"])
        last_review_raw = row["last_review_time"]
        last_review_time = datetime.fromisoformat(last_review_raw) if last_review_raw else None
        forgetting_probability = calculate_forgetting_probability(
            last_review_time=last_review_time,
            review_count=row["review_count"],
            created_at=created_at,
        )
        latest_review_result = get_latest_review_result(row["id"], user_id)
        mastery_score = calculate_mastery_score(
            {
                "review_count": row["review_count"],
                "error_count": row["error_count"],
                "forgetting_probability": forgetting_probability,
                "latest_review_result": latest_review_result,
            }
        )
        priority_score = calculate_priority_score(
            {
                "forgetting_probability": forgetting_probability,
                "error_count": row["error_count"],
                "mastery_score": mastery_score,
            }
        )

        recommendations.append(
            {
                "id": row["id"],
                "mistake_id": row["id"],
                "title": row["title"] or "未命名错题",
                "question": row["title"] or "未命名错题",
                "content": row["content"],
                "answer": row["content"],
                "image_path": row["image_path"],
                "notebook_id": row["notebook_id"],
                "notebook_name": row["notebook_name"] or "未命名错题本",
                "created_at": row["created_at"],
                "review_count": row["review_count"],
                "error_count": row["error_count"],
                "mistake_count": row["error_count"],
                "last_review_time": row["last_review_time"],
                "last_reviewed_at": row["last_review_time"],
                "forgetting_probability": round(float(forgetting_probability), 4),
                "mastery_score": mastery_score,
                "mastery_label": get_mastery_label(mastery_score),
                "priority_score": priority_score,
                "priority_label": get_priority_label(priority_score),
            }
        )

    recommendations.sort(
        key=lambda item: (item["priority_score"], item["forgetting_probability"]),
        reverse=True,
    )
    return recommendations[:limit]
