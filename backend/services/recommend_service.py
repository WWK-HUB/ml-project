from datetime import datetime
from typing import Dict, List

from backend.services.analysis_service import (
    calculate_mastery_score,
    calculate_priority_score,
    get_mastery_label,
    get_priority_label,
)
from backend.services.memory_service import calculate_forgetting_probability
from backend.services.mistake_service import (
    get_connection,
    get_difficulty_label,
    get_latest_review_result,
    init_db,
    normalize_difficulty,
)


def _days_since(moment: datetime, now: datetime) -> int:
    return max(0, (now.date() - moment.date()).days)


def _probability_percent(probability: float) -> int:
    normalized = max(0.0, min(float(probability or 0.0), 1.0))
    return int(round(normalized * 100))


def _build_recommendation_explanation(
    *,
    created_at: datetime,
    last_review_time: datetime | None,
    error_count: int,
    forgetting_probability: float,
    mastery_score: int,
    priority_score: int,
) -> Dict[str, object]:
    now = datetime.utcnow()
    probability_percent = _probability_percent(forgetting_probability)
    reasons: List[str] = []

    if last_review_time is None:
        review_gap_days = _days_since(created_at, now)
        if review_gap_days > 0:
            reasons.append(f"创建后 {review_gap_days} 天未复习")
        else:
            reasons.append("还没有复习记录")
    else:
        review_gap_days = _days_since(last_review_time, now)
        if review_gap_days > 0:
            reasons.append(f"{review_gap_days} 天没复习")
        else:
            reasons.append("今天已复习")

    if error_count >= 3:
        reasons.append(f"错误次数高（{error_count} 次）")
    elif error_count > 0:
        reasons.append(f"累计错误 {error_count} 次")

    reasons.append(f"遗忘概率 {probability_percent}%")

    if mastery_score <= 39:
        reasons.append("掌握度偏低")
    elif priority_score >= 70:
        reasons.append("复习优先级高")

    return {
        "recommendation_reasons": reasons,
        "recommendation_reason": " · ".join(reasons[:3]),
        "review_gap_days": review_gap_days,
        "forgetting_probability_percent": probability_percent,
    }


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
    finally:
        conn.close()

    recommendations: List[Dict[str, object]] = []
    for row in rows:
        created_at = datetime.fromisoformat(row["created_at"])
        last_review_raw = row["last_review_time"]
        last_review_time = datetime.fromisoformat(last_review_raw) if last_review_raw else None
        try:
            forgetting_probability = calculate_forgetting_probability(
                last_review_time=last_review_time,
                review_count=row["review_count"],
                created_at=created_at,
            )
        except Exception:
            forgetting_probability = 0.0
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
        explanation = _build_recommendation_explanation(
            created_at=created_at,
            last_review_time=last_review_time,
            error_count=int(row["error_count"] or 0),
            forgetting_probability=forgetting_probability,
            mastery_score=mastery_score,
            priority_score=priority_score,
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
                "subject": row["subject"] or "",
                "chapter": row["chapter"] or "",
                "knowledge_point": row["knowledge_point"] or "",
                "error_tags": row["error_tags"] or "",
                "difficulty": normalize_difficulty(row["difficulty"]),
                "difficulty_label": get_difficulty_label(row["difficulty"]),
                "notebook_id": row["notebook_id"],
                "notebook_name": row["notebook_name"] or "未命名错题本",
                "created_at": row["created_at"],
                "review_count": row["review_count"],
                "error_count": row["error_count"],
                "mistake_count": row["error_count"],
                "last_review_time": row["last_review_time"],
                "last_reviewed_at": row["last_review_time"],
                "is_favorite": bool(row["is_favorite"]),
                "forgetting_probability": round(float(forgetting_probability), 4),
                "mastery_score": mastery_score,
                "mastery_label": get_mastery_label(mastery_score),
                "priority_score": priority_score,
                "priority_label": get_priority_label(priority_score),
                **explanation,
            }
        )

    recommendations.sort(
        key=lambda item: (item["priority_score"], item["forgetting_probability"]),
        reverse=True,
    )
    return recommendations[:limit]
