from __future__ import annotations

from typing import Any


def _clamp_score(value: float) -> int:
    return max(0, min(100, int(round(value))))


def _get_value(mistake: Any, key: str, default: Any = None) -> Any:
    if isinstance(mistake, dict):
        return mistake.get(key, default)
    return getattr(mistake, key, default)


def calculate_mastery_score(mistake: Any) -> int:
    review_count = max(int(_get_value(mistake, "review_count", 0) or 0), 0)
    error_count = max(int(_get_value(mistake, "error_count", 0) or 0), 0)
    forgetting_probability = float(_get_value(mistake, "forgetting_probability", 0.0) or 0.0)
    latest_review_result = (_get_value(mistake, "latest_review_result", "") or "").strip().lower()

    review_bonus = min(review_count * 12.0, 40.0)
    error_penalty = min(error_count * 7.0, 32.0)
    forgetting_penalty = min(forgetting_probability * 35.0, 35.0)

    recent_result_adjustment = 0.0
    if latest_review_result == "correct":
        recent_result_adjustment = 12.0
    elif latest_review_result == "wrong":
        recent_result_adjustment = -12.0

    score = 55.0 + review_bonus - error_penalty - forgetting_penalty + recent_result_adjustment
    return _clamp_score(score)


def calculate_priority_score(mistake: Any) -> int:
    forgetting_probability = float(_get_value(mistake, "forgetting_probability", 0.0) or 0.0)
    error_count = max(int(_get_value(mistake, "error_count", 0) or 0), 0)
    mastery_score = max(int(_get_value(mistake, "mastery_score", 0) or 0), 0)

    forgetting_component = min(forgetting_probability * 55.0, 55.0)
    error_component = min(error_count * 6.0, 25.0)
    mastery_component = (100.0 - mastery_score) * 0.2

    score = forgetting_component + error_component + mastery_component
    return _clamp_score(score)


def get_mastery_label(score: int) -> str:
    if score <= 39:
        return "掌握较弱"
    if score <= 69:
        return "掌握一般"
    return "掌握较好"


def get_priority_label(score: int) -> str:
    if score <= 39:
        return "低优先级"
    if score <= 69:
        return "中优先级"
    return "高优先级"
