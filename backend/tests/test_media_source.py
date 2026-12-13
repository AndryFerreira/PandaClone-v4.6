from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient

from app.config import Settings
from app.controllers.media_source_controller import MediaSourceController
from app.models.media_models import CreateDownloadJobRequest
from app.services.media_source_manager import MediaSourceManager
from app.services.yt_dlp_service import YtDlpService
from fastapi import FastAPI


def build_test_app(tmp_path: Path) -> TestClient:
    settings = Settings(media_storage_dir=tmp_path, api_auth_token="")
    service = YtDlpService(settings)
    manager = MediaSourceManager(settings=settings, yt_dlp_service=service)
    controller = MediaSourceController(manager=manager)
    app = FastAPI()
    app.include_router(controller.router)
    return TestClient(app)


def test_validate_youtube_and_reject_private_host(tmp_path: Path):
    client = build_test_app(tmp_path)

    resp_ok = client.post(
        "/api/v1/sources/validate",
        json={"url": "https://www.youtube.com/watch?v=dQw4w9WgXcQ"},
    )
    assert resp_ok.status_code == 200
    data = resp_ok.json()
    assert data["is_valid"] is True
    assert data["provider"] == "youtube"
    assert data["video_id"] == "dQw4w9WgXcQ"

    resp_local = client.post(
        "/api/v1/sources/validate",
        json={"url": "https://127.0.0.1/video.mp4"},
    )
    assert resp_local.status_code == 200
    assert resp_local.json()["is_valid"] is False


def test_reject_unauthorized_job_creation(tmp_path: Path):
    client = build_test_app(tmp_path)
    resp = client.post(
        "/api/v1/sources/jobs",
        json={
            "url": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "user_authorized": False,
        },
    )
    assert resp.status_code == 403
    assert resp.json()["detail"]["code"] == "AUTHORIZATION_REQUIRED"


def test_metadata_enforces_duration_limit(tmp_path: Path):
    settings = Settings(media_storage_dir=tmp_path, max_duration_seconds=60)
    service = YtDlpService(settings)

    fake_info = {
        "id": "abc123",
        "title": "Long Video",
        "duration": 180,
        "width": 1920,
        "height": 1080,
        "formats": [
            {
                "format_id": "137",
                "ext": "mp4",
                "width": 1920,
                "height": 1080,
                "vcodec": "avc1",
                "acodec": "none",
            },
            {
                "format_id": "140",
                "ext": "m4a",
                "vcodec": "none",
                "acodec": "mp4a.40.2",
                "asr": 44100,
                "abr": 128.0,
            },
        ],
    }

    with patch("app.services.yt_dlp_service.YoutubeDL") as mock_ydl:
        mock_ydl.return_value.__enter__.return_value.extract_info.return_value = fake_info
        meta = service.fetch_metadata("https://www.youtube.com/watch?v=dQw4w9WgXcQ")

    assert meta.exceeds_limits is True
    assert meta.audio.has_audio is True
    assert meta.resolution_label == "1920x1080"
