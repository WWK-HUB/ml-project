# 智能复习系统

一个基于 Flask 的轻量级错题复习系统，支持用户登录、错题本管理、错题详情、复习记录，以及基于遗忘概率的“今日推荐复习”功能。

## 功能概览

- 用户注册、登录、登出
- 错题本创建与查看
- 错题新增、详情查看
- 标记“已复习”，自动更新复习次数和最后复习时间
- 根据遗忘概率生成今日推荐复习列表

## 技术栈

- Flask
- SQLite
- Jinja2
- Werkzeug Security

## 项目结构

```text
.
├─ app.py
├─ requirements.txt
├─ README.md
├─ mistakes.db
├─ models/
│  ├─ __init__.py
│  ├─ mistake.py
│  ├─ notebook.py
│  └─ user.py
├─ routes/
│  ├─ __init__.py
│  ├─ auth_routes.py
│  ├─ main_routes.py
│  └─ mistake_routes.py
├─ services/
│  ├─ __init__.py
│  ├─ memory_service.py
│  ├─ mistake_service.py
│  ├─ recommendation_service.py
│  └─ user_service.py
├─ static/
│  └─ css/
│     └─ style.css
└─ templates/
   ├─ base.html
   ├─ home.html
   ├─ login.html
   ├─ register.html
   ├─ notebooks.html
   ├─ notebook_new.html
   ├─ mistakes.html
   ├─ mistake_new.html
   └─ mistake_detail.html
```

## 运行方式

### 1. 进入项目目录

```powershell
cd "C:\Users\xiaoye\Desktop\机器学习"
```

### 2. 激活虚拟环境

```powershell
.\venv\Scripts\Activate.ps1
```

### 3. 安装依赖

```powershell
python -m pip install -r requirements.txt
```

### 4. 启动项目

```powershell
python app.py
```

启动后访问：

```text
http://127.0.0.1:5000
```

## 核心页面

- `/`：智能复习系统首页，展示今日推荐复习
- `/login`：登录
- `/register`：注册
- `/notebooks`：错题本列表
- `/notebooks/<notebook_id>/mistakes`：错题列表
- `/mistakes/<mistake_id>`：错题详情

## 说明

- 错题的遗忘概率由 `memory_service.py` 计算
- 今日推荐复习由 `recommendation_service.py` 按遗忘概率排序生成
- 所有错题本相关页面都需要登录后访问
