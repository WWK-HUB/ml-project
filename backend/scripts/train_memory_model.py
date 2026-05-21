import pickle
import random
from datetime import datetime, timedelta
from pathlib import Path
from typing import List, Tuple

from sklearn.ensemble import RandomForestRegressor


MODEL_PATH = Path(__file__).resolve().parent.parent / "models" / "memory_model.pkl"


def clamp(value: float, min_value: float = 0.0, max_value: float = 1.0) -> float:
    return max(min_value, min(max_value, value))


def make_training_data(seed: int = 42, n: int = 3000) -> Tuple[List[List[float]], List[float]]:
    rng = random.Random(seed)
    now = datetime.utcnow()

    x: List[List[float]] = []
    y: List[float] = []

    for _ in range(n):
        age_days = rng.uniform(1, 365)
        created_at = now - timedelta(days=age_days)

        review_count = rng.randint(0, 20)
        days_since_last_review = rng.uniform(0, age_days)
        last_review_time = now - timedelta(days=days_since_last_review)

        created_timestamp = created_at.timestamp()

        # 用一套可解释的规则生成训练目标，再交给回归模型学习。
        base = 0.08 + 0.00035 * age_days
        review_factor = 1.0 / (1.0 + 0.55 * review_count)
        raw_probability = 1.0 - pow(2.718281828, -(base * days_since_last_review * review_factor))
        noise = rng.uniform(-0.03, 0.03)
        forgetting_rate = clamp(raw_probability + noise)

        x.append([days_since_last_review, float(review_count), created_timestamp])
        y.append(forgetting_rate)

    return x, y


def train_and_save_model() -> Path:
    x, y = make_training_data()
    model = RandomForestRegressor(
        n_estimators=200,
        random_state=42,
        min_samples_leaf=3,
    )
    model.fit(x, y)

    MODEL_PATH.parent.mkdir(parents=True, exist_ok=True)
    with MODEL_PATH.open("wb") as file:
        pickle.dump(model, file)

    return MODEL_PATH


if __name__ == "__main__":
    model_path = train_and_save_model()
    print(f"Memory model saved to {model_path}")
