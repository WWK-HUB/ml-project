from __future__ import annotations

import pickle
from datetime import datetime
from functools import lru_cache
from pathlib import Path
from typing import Any, List


MODEL_PATH = Path(__file__).resolve().parent.parent / "models" / "memory_model.pkl"


def _clamp(value: float, min_value: float = 0.0, max_value: float = 1.0) -> float:
    return max(min_value, min(max_value, value))


@lru_cache(maxsize=1)
def load_memory_model() -> Any:
    if not MODEL_PATH.exists():
        raise FileNotFoundError(
            f"未找到记忆模型文件：{MODEL_PATH}。请先运行 train_memory_model.py 生成 models/memory_model.pkl"
        )

    with MODEL_PATH.open("rb") as file:
        model = pickle.load(file)

    if not hasattr(model, "predict"):
        raise TypeError("加载的记忆模型不支持 predict，无法计算遗忘概率")

    return model


def build_memory_features(
    last_review_time: datetime | None,
    review_count: int,
    created_at: datetime,
) -> List[float]:
    if created_at is None or not isinstance(created_at, datetime):
        raise TypeError("created_at 必须是 datetime 实例")

    if last_review_time is not None and not isinstance(last_review_time, datetime):
        raise TypeError("last_review_time 必须是 datetime 实例或 None")

    now = datetime.utcnow()
    safe_review_count = max(int(review_count), 0)
    effective_last_review_time = last_review_time or created_at

    days_since_last_review = max(
        (now - effective_last_review_time).total_seconds() / 86400.0,
        0.0,
    )
    created_timestamp = created_at.timestamp()

    return [days_since_last_review, float(safe_review_count), float(created_timestamp)]


def calculate_forgetting_probability(
    last_review_time: datetime | None,
    review_count: int,
    created_at: datetime,
) -> float:
    model = load_memory_model()
    features = [build_memory_features(last_review_time, review_count, created_at)]
    prediction = float(model.predict(features)[0])
    return _clamp(prediction)
