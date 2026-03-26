from flask import Flask, jsonify, render_template_string, request

import os
import random
from dataclasses import dataclass
from typing import List, Tuple

app = Flask(__name__)


@app.get("/")
def hello():
    return render_template_string(
        """
<!doctype html>
<html lang="zh-CN">
  <head>
    <meta charset="utf-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1" />
    <title>学习表现预测系统</title>
    <style>
      :root {
        --bg1: #e8f2ff;
        --bg2: #f5f9ff;
        --primary: #2f6bff;
        --primary2: #1e4ed8;
        --text: #0f172a;
        --muted: #64748b;
        --card: #ffffff;
        --border: rgba(15, 23, 42, 0.12);
      }

      body {
        margin: 0;
        font-family: system-ui, -apple-system, Segoe UI, Roboto, Arial, "Microsoft YaHei", sans-serif;
        min-height: 100vh;
        display: flex;
        align-items: center;
        justify-content: center;
        padding: 24px;
        color: var(--text);
        background:
          radial-gradient(1200px 600px at 10% 10%, var(--bg1), transparent),
          radial-gradient(1000px 500px at 90% 20%, #d9eaff, transparent),
          linear-gradient(180deg, var(--bg2), #ffffff);
      }

      .card {
        width: 100%;
        max-width: 720px;
        background: var(--card);
        border: 1px solid var(--border);
        border-radius: 16px;
        box-shadow: 0 10px 30px rgba(16, 24, 40, 0.08);
        padding: 24px;
      }

      h1 {
        font-size: 24px;
        margin: 0 0 6px;
      }

      .sub {
        margin: 0 0 18px;
        color: var(--muted);
        font-size: 13px;
        line-height: 1.5;
      }

      .stack {
        display: grid;
        gap: 12px;
      }

      .row {
        display: flex;
        gap: 12px;
        align-items: center;
      }

      input {
        width: 100%;
        padding: 12px 12px;
        font-size: 15px;
        border-radius: 12px;
        border: 1px solid var(--border);
        background: #fff;
        outline: none;
        transition: box-shadow 0.15s ease, border-color 0.15s ease;
      }

      input:focus {
        border-color: rgba(47, 107, 255, 0.7);
        box-shadow: 0 0 0 4px rgba(47, 107, 255, 0.15);
      }

      button {
        padding: 12px 16px;
        font-size: 15px;
        font-weight: 600;
        border: 0;
        border-radius: 12px;
        cursor: pointer;
        color: #fff;
        background: linear-gradient(135deg, var(--primary), var(--primary2));
        box-shadow: 0 10px 20px rgba(47, 107, 255, 0.25);
        transition: transform 0.05s ease, filter 0.15s ease;
        white-space: nowrap;
      }

      button:hover {
        filter: brightness(1.05);
      }

      button:active {
        transform: translateY(1px);
      }

      .hint {
        color: var(--muted);
        font-size: 13px;
        margin-top: 12px;
        line-height: 1.5;
      }

      .out {
        margin-top: 18px;
        padding: 16px;
        background: linear-gradient(180deg, #f8fbff, #ffffff);
        border: 1px solid var(--border);
        border-radius: 14px;
      }

      .label {
        font-weight: 700;
      }

      .err {
        color: #b00020;
        white-space: pre-wrap;
        margin-top: 10px;
      }

      code {
        background: #f1f5ff;
        padding: 2px 6px;
        border-radius: 8px;
        border: 1px solid rgba(47, 107, 255, 0.14);
      }
    </style>
  </head>
  <body>
    <div class="card">
      <h1>学习表现预测系统</h1>
      <p class="sub">输入学习时间、正确率和学习天数，点击预测得到 score 与学习建议。</p>

      <div class="stack">
        <div class="row">
          <input id="hours" type="number" step="0.1" min="0" placeholder="学习时间 hours（例如 3.5）" />
        </div>
        <div class="row">
          <input id="accuracy" type="number" step="0.01" min="0" max="1" placeholder="正确率 accuracy（0~1，例如 0.82）" />
        </div>
        <div class="row">
          <input id="days" type="number" step="1" min="0" placeholder="学习天数 days（例如 30）" />
          <button id="btn">预测</button>
        </div>
      </div>

      <div class="hint">接口：<code>/predict?hours=3.5&accuracy=0.82&days=30</code></div>

      <div class="out">
        <div><span class="label">预测分数 score：</span><span id="score">—</span></div>
        <div style="margin-top: 10px;"><span class="label">学习建议：</span><span id="advice">—</span></div>
        <div class="err" id="err"></div>
      </div>
    </div>

    <script>
      const $hours = document.getElementById('hours');
      const $accuracy = document.getElementById('accuracy');
      const $days = document.getElementById('days');
      const $btn = document.getElementById('btn');
      const $score = document.getElementById('score');
      const $advice = document.getElementById('advice');
      const $err = document.getElementById('err');

      async function doPredict() {
        $err.textContent = '';
        $score.textContent = '...';
        $advice.textContent = '...';

        const hours = Number($hours.value);
        const accuracy = Number($accuracy.value);
        const days = Number($days.value);
        if (!Number.isFinite(hours) || !Number.isFinite(accuracy) || !Number.isFinite(days)) {
          $score.textContent = '—';
          $err.textContent = '请填写有效数字：hours、accuracy、days';
          return;
        }
        if (accuracy < 0 || accuracy > 1) {
          $score.textContent = '—';
          $err.textContent = 'accuracy 必须在 0 到 1 之间';
          return;
        }

        try {
          const q = new URLSearchParams({
            hours: String(hours),
            accuracy: String(accuracy),
            days: String(days)
          });
          const resp = await fetch(`/predict?${q.toString()}`);
          const data = await resp.json();
          if (!resp.ok) {
            $score.textContent = '—';
            $err.textContent = data?.error ?? '请求失败';
            return;
          }
          $score.textContent = data.score;
          $advice.textContent = data.advice ?? '—';
        } catch (e) {
          $score.textContent = '—';
          $advice.textContent = '—';
          $err.textContent = String(e);
        }
      }

      $btn.addEventListener('click', doPredict);
      function onEnterPredict(e) {
        if (e.key === 'Enter') doPredict();
      }
      $hours.addEventListener('keydown', onEnterPredict);
      $accuracy.addEventListener('keydown', onEnterPredict);
      $days.addEventListener('keydown', onEnterPredict);
    </script>
  </body>
</html>
"""
    )


# -------------------------
# 简单机器学习：3特征线性回归（纯 Python）
# 用模拟数据训练：
# score ≈ w_hours*hours + w_accuracy*accuracy + w_days*days + bias
# -------------------------


@dataclass(frozen=True)
class LinearRegression3F:
    w_hours: float
    w_accuracy: float
    w_days: float
    bias: float

    def predict(self, hours: float, accuracy: float, days: float) -> float:
        return self.w_hours * hours + self.w_accuracy * accuracy + self.w_days * days + self.bias


def solve_linear_system(a: List[List[float]], b: List[float]) -> List[float]:
    """
    用高斯消元解线性方程组 A * x = b（小矩阵版本，适合教学示例）
    """
    n = len(a)
    # 构造增广矩阵
    m = [row[:] + [b[i]] for i, row in enumerate(a)]

    for col in range(n):
        # 选主元（提高稳定性）
        pivot = max(range(col, n), key=lambda r: abs(m[r][col]))
        if abs(m[pivot][col]) < 1e-12:
            raise ValueError("矩阵不可逆，无法求解")
        if pivot != col:
            m[col], m[pivot] = m[pivot], m[col]

        # 主元行归一化
        pivot_val = m[col][col]
        for j in range(col, n + 1):
            m[col][j] /= pivot_val

        # 消元
        for r in range(n):
            if r == col:
                continue
            factor = m[r][col]
            for j in range(col, n + 1):
                m[r][j] -= factor * m[col][j]

    return [m[i][n] for i in range(n)]


def fit_linear_regression_3f(points: List[Tuple[float, float, float, float]]) -> LinearRegression3F:
    """
    用正规方程拟合多元线性回归：
      w = (X^T X)^(-1) X^T y
    这里特征是 [hours, accuracy, days, 1]
    """
    if len(points) < 4:
        raise ValueError("至少需要 4 个样本")

    # 累加得到 X^T X 和 X^T y（4x4 / 4x1）
    xtx = [[0.0] * 4 for _ in range(4)]
    xty = [0.0] * 4

    for hours, accuracy, days, score in points:
        x = [hours, accuracy, days, 1.0]
        for i in range(4):
            xty[i] += x[i] * score
            for j in range(4):
                xtx[i][j] += x[i] * x[j]

    w = solve_linear_system(xtx, xty)
    return LinearRegression3F(w_hours=w[0], w_accuracy=w[1], w_days=w[2], bias=w[3])


def make_fake_training_data(seed: int = 42, n: int = 60) -> List[Tuple[float, float, float, float]]:
    """
    模拟数据（可解释）：
      hours    : 0~10
      accuracy : 0~1
      days     : 1~60
      score    : 20 + 2.5*hours + 40*accuracy + 0.3*days + noise
    """
    rng = random.Random(seed)
    data: List[Tuple[float, float, float, float]] = []
    for _ in range(n):
        hours = rng.uniform(0, 10)
        accuracy = rng.uniform(0.4, 1.0)
        days = rng.uniform(1, 60)
        noise = rng.uniform(-3, 3)
        score = 20 + 2.5 * hours + 40 * accuracy + 0.3 * days + noise
        data.append((hours, accuracy, days, score))
    return data


MODEL = fit_linear_regression_3f(make_fake_training_data())


def make_advice(hours: float, accuracy: float, days: float) -> str:
    """
    简单规则给学习建议（不使用复杂 AI）。
    """
    tips: List[str] = []
    if hours < 2:
        tips.append("hours 太低，建议增加学习时间。")
    if accuracy < 0.6:
        tips.append("accuracy 较低，建议多练习提高正确率。")
    if days < 7:
        tips.append("days 太少，建议坚持学习。")

    if not tips:
        tips.append("学习情况不错，建议继续保持并适当复盘。")

    return " ".join(tips)


@app.route("/predict", methods=["GET", "POST"])
def predict():
    """
    GET  : /predict?hours=3.5&accuracy=0.82&days=30
    POST : JSON {"hours": 3.5, "accuracy": 0.82, "days": 30}
    """
    hours_value = None
    accuracy_value = None
    days_value = None

    if request.method == "GET":
        hours_value = request.args.get("hours", type=float)
        accuracy_value = request.args.get("accuracy", type=float)
        days_value = request.args.get("days", type=float)
    else:
        payload = request.get_json(silent=True) or {}
        try:
            hours_value = float(payload.get("hours"))
            accuracy_value = float(payload.get("accuracy"))
            days_value = float(payload.get("days"))
        except (TypeError, ValueError):
            hours_value = None
            accuracy_value = None
            days_value = None

    if (
        hours_value is None
        or accuracy_value is None
        or days_value is None
        or accuracy_value < 0
        or accuracy_value > 1
    ):
        return jsonify(
            {
                "error": "参数无效。示例：/predict?hours=3.5&accuracy=0.82&days=30（accuracy 范围 0~1）"
            }
        ), 400

    score = MODEL.predict(hours_value, accuracy_value, days_value)
    advice = make_advice(hours_value, accuracy_value, days_value)
    return jsonify(
        {
            "hours": hours_value,
            "accuracy": accuracy_value,
            "days": days_value,
            "score": round(score, 2),
            "advice": advice,
            "model": {
                "w_hours": round(MODEL.w_hours, 4),
                "w_accuracy": round(MODEL.w_accuracy, 4),
                "w_days": round(MODEL.w_days, 4),
                "bias": round(MODEL.bias, 4),
            },
        }
    )


if __name__ == "__main__":
    # Render/生产环境会用 gunicorn 启动（见 README），这里主要用于本地开发。
    port = int(os.environ.get("PORT", "5000"))
    app.run(host="0.0.0.0", port=port, debug=False)

