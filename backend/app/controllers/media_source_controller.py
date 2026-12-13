import hmac
from pathlib import Path
from typing import Optional

from fastapi import APIRouter, BackgroundTasks, Depends, Header, HTTPException
from fastapi.responses import FileResponse

from app.config import Settings, get_settings
from app.models.media_models import (
    CreateDownloadJobRequest,
    DownloadJob,
    MediaMetadata,
    MetadataRequest,
    UrlValidationRequest,
    UrlValidationResponse,
)
from app.services.media_source_manager import MediaSourceManager
from app.services.yt_dlp_service import MediaSourceError


class MediaSourceController:
    """FastAPI router controller for validating URLs, reading metadata, and processing authorized sources."""

    def __init__(self, manager: MediaSourceManager):
        self.manager = manager
        self.router = APIRouter(prefix="/api/v1/sources", tags=["MediaSources"])
        self._register_routes()

    def _verify_auth(
        self,
        authorization: Optional[str] = Header(default=None),
        settings: Settings = Depends(get_settings),
    ) -> None:
        expected = settings.api_auth_token.strip()
        if not expected:
            return
        if not authorization or not authorization.startswith("Bearer "):
            raise HTTPException(status_code=401, detail="Token Bearer requerido.")
        provided = authorization.removeprefix("Bearer ").strip()
        if not hmac.compare_digest(provided, expected):
            raise HTTPException(status_code=403, detail="Token Bearer inválido.")

    def _register_routes(self) -> None:
        @self.router.post(
            "/validate",
            response_model=UrlValidationResponse,
            dependencies=[Depends(self._verify_auth)],
        )
        def validate_source(payload: UrlValidationRequest) -> UrlValidationResponse:
            return self.manager.validate_url(payload.url)

        @self.router.post(
            "/metadata",
            response_model=MediaMetadata,
            dependencies=[Depends(self._verify_auth)],
        )
        def get_metadata(payload: MetadataRequest) -> MediaMetadata:
            try:
                return self.manager.inspect_metadata(payload.url)
            except MediaSourceError as exc:
                raise HTTPException(status_code=exc.status_code, detail={"code": exc.code, "message": exc.message})

        @self.router.post(
            "/jobs",
            response_model=DownloadJob,
            status_code=202,
            dependencies=[Depends(self._verify_auth)],
        )
        async def create_download_job(
            payload: CreateDownloadJobRequest,
            background_tasks: BackgroundTasks,
        ) -> DownloadJob:
            try:
                job = self.manager.start_download_job(payload)
                background_tasks.add_task(self.manager.execute_download_job, job.job_id, payload)
                return job
            except MediaSourceError as exc:
                raise HTTPException(status_code=exc.status_code, detail={"code": exc.code, "message": exc.message})

        @self.router.get(
            "/jobs/{job_id}",
            response_model=DownloadJob,
            dependencies=[Depends(self._verify_auth)],
        )
        def get_job_status(job_id: str) -> DownloadJob:
            try:
                return self.manager.get_job(job_id)
            except MediaSourceError as exc:
                raise HTTPException(status_code=exc.status_code, detail={"code": exc.code, "message": exc.message})

        @self.router.get(
            "/jobs/{job_id}/media",
            dependencies=[Depends(self._verify_auth)],
        )
        def download_prepared_media(job_id: str) -> FileResponse:
            try:
                job = self.manager.get_job(job_id)
            except MediaSourceError as exc:
                raise HTTPException(status_code=exc.status_code, detail={"code": exc.code, "message": exc.message})

            if not job.prepared_media_path:
                raise HTTPException(status_code=409, detail="El archivo multimedia aún no está listo.")
            media_path = Path(job.prepared_media_path)
            if not media_path.exists():
                raise HTTPException(status_code=404, detail="Archivo multimedia no encontrado en almacenamiento.")
            return FileResponse(path=str(media_path), media_type="video/mp4", filename=media_path.name)
