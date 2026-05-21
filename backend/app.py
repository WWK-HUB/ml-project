import os

from flask import Flask, session

from backend.config import SECRET_KEY, STATIC_FOLDER, TEMPLATE_FOLDER, UPLOAD_FOLDER
from backend.routes.api_routes import api_bp
from web.routes.auth_routes import auth_bp
from web.routes.main_routes import main_bp
from web.routes.mistake_routes import mistake_bp


app = Flask(
    __name__,
    template_folder=str(TEMPLATE_FOLDER),
    static_folder=str(STATIC_FOLDER),
)
app.secret_key = SECRET_KEY
app.config["UPLOAD_FOLDER"] = str(UPLOAD_FOLDER)

app.register_blueprint(auth_bp)
app.register_blueprint(main_bp)
app.register_blueprint(mistake_bp)
app.register_blueprint(api_bp)


@app.context_processor
def inject_auth_user():
    return {
        "current_user_id": session.get("user_id"),
        "current_username": session.get("username"),
    }


if __name__ == "__main__":
    port = int(os.environ.get("PORT", "5000"))
    app.run(host="0.0.0.0", port=port, debug=False)
