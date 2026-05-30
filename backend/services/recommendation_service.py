from datetime import datetime
from typing import Dict, List

from backend.services.memory_service import calculate_forgetting_probability
from backend.services.mistake_service import (
    get_connection,
    get_difficulty_label,
    init_db,
    normalize_difficulty,
)
from backend.services.recommend_service import _build_recommendation_explanation


def get_today_recommendations(user_id: int, limit: int = 5) -> List[Dict[str, object]]:
    """
    获取当前用户今日推荐复习的错题：
    1. 查询当前用户的所有错题及所属错题本名称
    2. 计算每道错题的遗忘概率
    3. 按遗忘概率从高到低排序
    4. 返回前 limit 条
    """
    if limit <= 0:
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
                   m.subject,
                   m.chapter,
                   m.knowledge_point,
                   m.error_tags,
                   m.difficulty,
                   m.notebook_id,
                   m.created_at,
                   m.error_count,
                   m.review_count,
                   m.last_review_time,
                   m.is_favorite,
                   n.name AS notebook_name
            FROM mistake AS m
            JOIN notebook AS n
              ON n.id = m.notebook_id
            WHERE n.user_id = ?
            """,
            (user_id,),
        )
        rows = cur.fetchall()

        recommendations: List[Dict[str, object]] = []
        for row in rows:
            created_at = datetime.fromisoformat(row["created_at"])
            last_review_raw = row["last_review_time"]
            last_review_time = (
                datetime.fromisoformat(last_review_raw) if last_review_raw else None
            )
            try:
                forgetting_rate = calculate_forgetting_probability(
                    last_review_time=last_review_time,
                    review_count=row["review_count"],
                    created_at=created_at,
                )
            except Exception:
                forgetting_rate = 0.0
            error_count = int(row["error_count"] or 0)
            explanation = _build_recommendation_explanation(
                created_at=created_at,
                last_review_time=last_review_time,
                error_count=error_count,
                forgetting_probability=forgetting_rate,
                mastery_score=50,
                priority_score=int(round(float(forgetting_rate or 0.0) * 100)),
            )
            recommendations.append(
                {
                    "mistake_id": row["id"],
                    "id": row["id"],
                    "title": row["title"] or "未命名错题",
                    "question": row["title"] or "未命名错题",
                    "content": row["content"],
                    "answer": row["content"],
                    "subject": row["subject"] or "",
                    "chapter": row["chapter"] or "",
                    "knowledge_point": row["knowledge_point"] or "",
                    "error_tags": row["error_tags"] or "",
                    "difficulty": normalize_difficulty(row["difficulty"]),
                    "difficulty_label": get_difficulty_label(row["difficulty"]),
                    "notebook_id": row["notebook_id"],
                    "notebook_name": row["notebook_name"] or "未命名错题本",
                    "forgetting_rate": round(float(forgetting_rate), 4),
                    "forgetting_probability": round(float(forgetting_rate), 4),
                    "review_count": row["review_count"],
                    "error_count": error_count,
                    "mistake_count": error_count,
                    "last_review_time": row["last_review_time"],
                    "last_reviewed_at": row["last_review_time"],
                    "is_favorite": bool(row["is_favorite"]),
                    **explanation,
                }
            )

        recommendations.sort(key=lambda item: item["forgetting_rate"], reverse=True)
        return recommendations[:limit]
    finally:
        conn.close()
