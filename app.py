import os

from flask import Flask, session

from routes.auth_routes import auth_bp
from routes.main_routes import main_bp
from routes.mistake_routes import mistake_bp


app = Flask(__name__)
app.secret_key = os.environ.get("SECRET_KEY", "dev-secret-key-change-me")

app.register_blueprint(auth_bp)
app.register_blueprint(main_bp)
app.register_blueprint(mistake_bp)


@app.context_processor
def inject_auth_user():
    return {
        "current_user_id": session.get("user_id"),
        "current_username": session.get("username"),
    }


if __name__ == "__main__":
    port = int(os.environ.get("PORT", "5000"))
    app.run(host="0.0.0.0", port=port, debug=False)
