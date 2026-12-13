from fastapi import FastAPI

from app.config import get_settings
from app.controllers.media_source_controller import MediaSourceController
from app.services.media_source_manager import MediaSourceManager
from app.services.yt_dlp_service import YtDlpService


def create_app() -> FastAPI:
    settings = get_settings()
    app = FastAPI(
        title=settings.app_name,
        version="1.0.0",
        description="Backend REST modular para validación, extracción autorizada con yt-dlp y preparación FFmpeg de ViralClip AI.",
    )

    yt_dlp_service = YtDlpService(settings)
    manager = MediaSourceManager(settings=settings, yt_dlp_service=yt_dlp_service)
    controller = MediaSourceController(manager=manager)
    app.include_router(controller.router)

    @app.get("/health")
    def health_check():
        return {"status": "ok", "service": settings.app_name}

    return app


app = create_app()
