from __future__ import annotations

from typing import Any


KEYWORD_SUGGESTIONS = {
    "公式": (
        "公式理解或套用不够熟练",
        "把相关公式单独整理出来，标注每个变量的含义和适用条件",
    ),
    "计算": (
        "计算过程可能缺少逐步校验",
        "重做时把关键计算步骤写完整，并检查单位、符号和中间结果",
    ),
    "函数": (
        "函数概念或调用关系理解不够稳定",
        "画出函数输入、处理过程和输出结果，再完成一道同类题",
    ),
    "循环": (
        "循环边界或执行顺序容易混淆",
        "手动模拟一次循环过程，重点检查初始值、终止条件和更新语句",
    ),
    "数组": (
        "数组下标或元素关系掌握不够清晰",
        "用表格列出下标和值，重点复盘越界和顺序问题",
    ),
}


def _clamp_score(value: float) -> int:
    return max(0, min(100, int(round(value))))


def _get_value(mistake: Any, key: str, default: Any = None) -> Any:
    if isinstance(mistake, dict):
        return mistake.get(key, default)
    return getattr(mistake, key, default)


def _append_unique(items: list[str], value: str) -> None:
    if value and value not in items:
        items.append(value)


def _text_value(mistake: Any, *keys: str) -> str:
    for key in keys:
        value = _get_value(mistake, key, "")
        if value is not None and str(value).strip():
            return str(value).strip()
    return ""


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


def generate_rule_based_ai_analysis(
    mistake: Any,
    forgetting_probability: float = 0.0,
) -> dict[str, Any]:
    title = _text_value(mistake, "title", "question")
    content = _text_value(mistake, "content", "answer")
    review_count = max(int(_get_value(mistake, "review_count", 0) or 0), 0)
    error_count = max(
        int(
            _get_value(
                mistake,
                "mistake_count",
                _get_value(mistake, "error_count", 0),
            )
            or 0
        ),
        0,
    )
    probability = max(0.0, min(float(forgetting_probability or 0.0), 1.0))

    possible_reasons: list[str] = []
    study_suggestions: list[str] = []
    analysis_parts: list[str] = []

    if error_count >= 3:
        _append_unique(possible_reasons, "该题多次出错，可能是核心知识点还不稳定")
        _append_unique(study_suggestions, "把这道题标记为重点题，连续几天短间隔复习")
        analysis_parts.append("这道题已经多次出错，建议作为近期重点复习对象。")
    elif error_count > 0:
        _append_unique(possible_reasons, "解题过程存在容易重复犯错的细节")

    if review_count <= 1:
        _append_unique(possible_reasons, "复习次数较少，记忆还没有形成稳定巩固")
        _append_unique(study_suggestions, "今天先完整复习一遍，隔天再次检查是否真正掌握")
        analysis_parts.append("这道题复习次数较少，建议加入近期复习计划。")
    elif review_count >= 5 and error_count == 0:
        analysis_parts.append("这道题已有多次复习记录，整体掌握情况较稳定。")

    if probability >= 0.6:
        review_priority = "high"
        _append_unique(possible_reasons, "遗忘概率较高，近期不复习可能再次遗忘")
        _append_unique(study_suggestions, "先不看答案独立重做一遍，再对照解析修正思路")
        analysis_parts.append("系统判断这道题遗忘风险较高，需要优先复习。")
    elif probability >= 0.35 or error_count >= 2:
        review_priority = "medium"
        _append_unique(possible_reasons, "部分知识点还需要继续巩固")
        _append_unique(study_suggestions, "完成一道同类型题，确认方法能够迁移使用")
    else:
        review_priority = "low"
        _append_unique(possible_reasons, "当前遗忘风险较低，但仍建议保持周期复习")
        _append_unique(study_suggestions, "按正常复习节奏回顾题目，保持熟悉度")

    text_blob = f"{title} {content}"
    for keyword, (reason, suggestion) in KEYWORD_SUGGESTIONS.items():
        if keyword in text_blob:
            _append_unique(possible_reasons, reason)
            _append_unique(study_suggestions, suggestion)

    if len(title) + len(content) < 20 or len(content) < 8:
        _append_unique(possible_reasons, "题目或解析信息较少，系统可分析的线索有限")
        _append_unique(study_suggestions, "补充完整解析、易错点或正确解法，方便后续更准确分析")
        analysis_parts.append("当前题目或解析内容偏少，建议补充更多解题过程和易错点。")

    _append_unique(possible_reasons, "概念理解不完整")
    _append_unique(possible_reasons, "审题不够仔细")
    _append_unique(possible_reasons, "解题步骤不熟练")
    _append_unique(study_suggestions, "先回顾题目涉及的基础概念")
    _append_unique(study_suggestions, "重新独立完成一遍同类型题")
    _append_unique(study_suggestions, "隔天再次复习，检查是否真正掌握")

    if not analysis_parts:
        analysis_parts.append(
            "这道题可能是因为概念理解不够清晰，建议重新梳理相关知识点。"
        )

    return {
        "analysis": "".join(analysis_parts),
        "possible_reasons": possible_reasons[:6],
        "study_suggestions": study_suggestions[:6],
        "review_priority": review_priority,
    }
