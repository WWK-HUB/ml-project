# 最基础 Flask 项目

## 运行方式（PowerShell）

进入项目目录：

```bash
cd "c:\Users\xiaoye\Desktop\机器学习"
```

安装依赖：

```bash
python -m pip install -r requirements.txt
```

启动：

```bash
python app.py
```

浏览器访问：

- `http://127.0.0.1:5000` -> 显示 `Hello ML Project`

## 部署到 Render（生产）

### requirements.txt

已包含生产启动所需的 `gunicorn`。

### Render 启动命令（Start Command）

在 Render 的 Web Service 设置里填写：

```bash
gunicorn app:app --bind 0.0.0.0:$PORT
```

Render 会自动设置环境变量 `PORT`，不需要你手动写端口。

### 本地运行说明（Windows）

- Windows 本地开发建议继续用：

```bash
python app.py
```

- `gunicorn` 主要用于 Linux/Render（在 Windows 上通常无法运行）。


