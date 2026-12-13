import asyncio
import shutil
import threading
import uuid
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, Optional

from app.config import Settings
from app.models.media_models import (
    CreateDownloadJobRequest,
    DownloadJob,
    JobState,
    MediaMetadata,
    SourceProvider,
    UrlValidationResponse,
)
from app.services.yt_dlp_service import MediaSourceError, YtDlpService


class MediaSourceManager:
    """
    Coordinates URL validation, metadata retrieval, authorization enforcement,
    background extraction via YtDlpService, and FFmpeg-ready file preparation.
    """

    def __init__(self, settings: Settings, yt_dlp_service: Optional[YtDlpService] = None):
        self.settings = settings
        self.yt_dlp_service = yt_dlp_service or YtDlpService(settings)
        self._jobs: Dict[str, DownloadJob] = {}
        self._lock = threading.Lock()

    def validate_url(self, url: str) -> UrlValidationResponse:
        return self.yt_dlp_service.validate_and_detect(url)

    def inspect_metadata(self, url: str) -> MediaMetadata:
        return self.yt_dlp_service.fetch_metadata(url)

    def start_download_job(self, request: CreateDownloadJobRequest) -> DownloadJob:
        if not request.user_authorized:
            raise MediaSourceError(
                code="AUTHORIZATION_REQUIRED",
                message="Debes confirmar que eres titular o cuentas con autorización legítima para procesar esta fuente.",
                status_code=403,
            )

        validation = self.yt_dlp_service.validate_and_detect(request.url)
        if not validation.is_valid:
            raise MediaSourceError("INVALID_URL", validation.reason, status_code=400)

        job_id = str(uuid.uuid4())
        job = DownloadJob(
            job_id=job_id,
            source_url=validation.normalized_url,
            provider=validation.provider,
            state=JobState.QUEUED,
            stage_label="Trabajo en cola para verificación y extracción autorizada",
            progress=0.05,
        )
        with self._lock:
            self._jobs[job_id] = job
        return job

    async def execute_download_job(self, job_id: str, request: CreateDownloadJobRequest) -> None:
        self._update_job(
            job_id,
            state=JobState.VALIDATING,
            stage_label="Validando permisos y límites de extracción…",
            progress=0.10,
        )

        def _on_progress(fraction: float) -> None:
            self._update_job(
                job_id,
                state=JobState.DOWNLOADING,
                stage_label=f"Extrayendo multimedia autorizada ({int(fraction * 100)}%)…",
                progress=round(0.15 + fraction * 0.75, 3),
            )

        try:
            self._update_job(
                job_id,
                state=JobState.FETCHING_METADATA,
                stage_label="Consultando metadatos y formatos disponibles…",
                progress=0.15,
            )
            media_path, metadata = await asyncio.to_thread(
                self.yt_dlp_service.download_authorized_media,
                request.url,
                self.settings.media_storage_dir,
                job_id,
                request.max_height,
                request.max_duration_seconds,
                request.max_filesize_mb,
                _on_progress,
            )

            self._update_job(
                job_id,
                state=JobState.PREPARING_FFMPEG,
                stage_label="Verificando archivo multimedia para FFmpeg…",
                progress=0.92,
                metadata=metadata,
            )

            ffmpeg_available = shutil.which("ffmpeg") is not None
            filesize = media_path.stat().st_size if media_path.exists() else 0

            self._update_job(
                job_id,
                state=JobState.READY_FOR_FFMPEG,
                stage_label=(
                    "Archivo multimedia listo para procesamiento con FFmpeg"
                    if ffmpeg_available
                    else "Archivo multimedia descargado y preparado (instala ffmpeg en PATH para transcodificación)"
                ),
                progress=1.0,
                metadata=metadata,
                prepared_media_path=str(media_path),
                ffmpeg_input_ready=True,
                filesize_bytes=filesize,
            )
        except MediaSourceError as exc:
            self._update_job(
                job_id,
                state=JobState.REJECTED if exc.status_code == 403 else JobState.FAILED,
                stage_label="No se pudo procesar la fuente",
                progress=0.0,
                error_code=exc.code,
                error_message=exc.message,
            )
        except Exception as exc:
            self._update_job(
                job_id,
                state=JobState.FAILED,
                stage_label="Error interno durante la extracción",
                progress=0.0,
                error_code="INTERNAL_ERROR",
                error_message=str(exc),
            )

    def get_job(self, job_id: str) -> DownloadJob:
        with self._lock:
            job = self._jobs.get(job_id)
        if not job:
            raise MediaSourceError("JOB_NOT_FOUND", f"No existe el trabajo {job_id}.", status_code=404)
        return job

    def _update_job(self, job_id: str, **updates) -> None:
        with self._lock:
            current = self._jobs.get(job_id)
            if not current:
                return
            updates["updated_at"] = datetime.now(timezone.utc)
            self._jobs[job_id] = current.model_copy(update=updates)
