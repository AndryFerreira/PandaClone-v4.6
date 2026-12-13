from functools import lru_cache
from pathlib import Path
from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    app_name: str = "ViralClip AI Media Backend"
    api_auth_token: str = ""
    media_storage_dir: Path = Path("./storage/media")
    max_duration_seconds: int = 3600
    max_filesize_mb: int = 1024
    max_resolution_height: int = 1080
    yt_dlp_socket_timeout: int = 20
    allow_http_sources: bool = False

    model_config = {
        "env_prefix": "VIRALCLIP_",
        "env_file": ".env",
        "extra": "ignore",
    }


@lru_cache
def get_settings() -> Settings:
    settings = Settings()
    settings.media_storage_dir.mkdir(parents=True, exist_ok=True)
    return settings
