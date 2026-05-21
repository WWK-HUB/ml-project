from datetime import datetime
from typing import Dict, List

from backend.services.memory_service import calculate_forgetting_probability
from backend.services.mistake_service import get_connection, init_db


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
                   m.notebook_id,
                   m.created_at,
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

        recommendations: List[Dict[str, object]] = []
        for row in rows:
            created_at = datetime.fromisoformat(row["created_at"])
            last_review_raw = row["last_review_time"]
            last_review_time = (
                datetime.fromisoformat(last_review_raw) if last_review_raw else None
            )
            forgetting_rate = calculate_forgetting_probability(
                last_review_time=last_review_time,
                review_count=row["review_count"],
                created_at=created_at,
            )
            recommendations.append(
                {
                    "mistake_id": row["id"],
                    "title": row["title"] or "未命名错题",
                    "notebook_id": row["notebook_id"],
                    "notebook_name": row["notebook_name"] or "未命名错题本",
                    "forgetting_rate": round(float(forgetting_rate), 4),
                }
            )

        recommendations.sort(key=lambda item: item["forgetting_rate"], reverse=True)
        return recommendations[:limit]
    finally:
        conn.close()
