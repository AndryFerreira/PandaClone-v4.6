import ipaddress
import socket
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple
from urllib.parse import parse_qs, urlparse

from yt_dlp import YoutubeDL
from yt_dlp.utils import DownloadError, ExtractorError

from app.config import Settings
from app.models.media_models import (
    AudioTrackInfo,
    FormatOption,
    MediaMetadata,
    SourceProvider,
    UrlValidationResponse,
)


class MediaSourceError(Exception):
    def __init__(self, code: str, message: str, status_code: int = 400):
        super().__init__(message)
        self.code = code
        self.message = message
        self.status_code = status_code


class YtDlpService:
    """
    Service wrapping yt-dlp with strict URL/SSRF validation, configurable limits,
    real metadata inspection, and zero DRM/auth circumvention.
    """

    def __init__(self, settings: Settings):
        self.settings = settings

    def validate_and_detect(self, raw_url: str) -> UrlValidationResponse:
        cleaned = raw_url.strip()
        if not cleaned:
            return UrlValidationResponse(
                is_valid=False,
                normalized_url="",
                provider=SourceProvider.UNKNOWN,
                reason="La URL está vacía.",
            )

        parsed = urlparse(cleaned)
        allowed_schemes = ("https", "http") if self.settings.allow_http_sources else ("https",)
        if parsed.scheme.lower() not in allowed_schemes or not parsed.netloc:
            return UrlValidationResponse(
                is_valid=False,
                normalized_url="",
                provider=SourceProvider.UNKNOWN,
                reason="Solo se permiten URLs HTTPS válidas con dominio público.",
            )

        host = (parsed.hostname or "").lower()
        if not host or self._is_private_or_local_host(host):
            return UrlValidationResponse(
                is_valid=False,
                normalized_url="",
                provider=SourceProvider.UNKNOWN,
                reason="El dominio apunta a una red local o restringida.",
            )

        provider, video_id, is_live_hint = self._detect_provider(parsed, host)
        return UrlValidationResponse(
            is_valid=True,
            normalized_url=cleaned,
            provider=provider,
            video_id=video_id,
            is_live_hint=is_live_hint,
            reason=f"URL válida detectada para proveedor: {provider.value}.",
        )

    def fetch_metadata(
        self,
        url: str,
        max_height: Optional[int] = None,
        max_duration_seconds: Optional[int] = None,
        max_filesize_mb: Optional[int] = None,
    ) -> MediaMetadata:
        validation = self.validate_and_detect(url)
        if not validation.is_valid:
            raise MediaSourceError("INVALID_URL", validation.reason, status_code=400)

        ydl_opts = self._base_ydl_options()
        try:
            with YoutubeDL(ydl_opts) as ydl:
                info = ydl.extract_info(validation.normalized_url, download=False)
        except (DownloadError, ExtractorError) as exc:
            raise self._map_ytdlp_error(exc) from exc
        except Exception as exc:
            raise MediaSourceError(
                "METADATA_ERROR",
                f"No se pudieron obtener metadatos: {exc}",
                status_code=502,
            ) from exc

        if not info or not isinstance(info, dict):
            raise MediaSourceError(
                "EMPTY_METADATA",
                "La fuente no devolvió información multimedia utilizable.",
                status_code=422,
            )

        if info.get("drm") or info.get("is_drm"):
            raise MediaSourceError(
                "DRM_PROTECTED",
                "El contenido está protegido con DRM y no puede procesarse.",
                status_code=403,
            )

        formats_raw = info.get("formats") or []
        formats: List[FormatOption] = []
        best_width = info.get("width")
        best_height = info.get("height")
        best_audio = AudioTrackInfo(has_audio=False)

        for fmt in formats_raw:
            vcodec = fmt.get("vcodec")
            acodec = fmt.get("acodec")
            has_video = bool(vcodec and vcodec != "none")
            has_audio = bool(acodec and acodec != "none")
            height = fmt.get("height")
            width = fmt.get("width")
            if has_video and height and (best_height is None or height > best_height):
                best_height = height
                best_width = width
            if has_audio and not best_audio.has_audio:
                best_audio = AudioTrackInfo(
                    has_audio=True,
                    codec=acodec,
                    sample_rate_hz=fmt.get("asr"),
                    bitrate_kbps=fmt.get("abr"),
                    channels=fmt.get("audio_channels"),
                    language=fmt.get("language"),
                )
            formats.append(
                FormatOption(
                    format_id=str(fmt.get("format_id", "")),
                    ext=str(fmt.get("ext", "")),
                    resolution=fmt.get("resolution")
                    or (f"{width}x{height}" if width and height else None),
                    width=width,
                    height=height,
                    fps=fmt.get("fps"),
                    vcodec=vcodec,
                    acodec=acodec,
                    filesize_bytes=fmt.get("filesize") or fmt.get("filesize_approx"),
                    has_video=has_video,
                    has_audio=has_audio,
                )
            )

        duration = info.get("duration")
        duration_int = int(duration) if isinstance(duration, (int, float)) else None
        effective_max_dur = max_duration_seconds or self.settings.max_duration_seconds
        effective_max_height = max_height or self.settings.max_resolution_height
        effective_max_bytes = (max_filesize_mb or self.settings.max_filesize_mb) * 1024 * 1024

        exceeds = False
        violation = None
        if duration_int is not None and duration_int > effective_max_dur:
            exceeds = True
            violation = (
                f"La duración ({duration_int}s) supera el límite permitido ({effective_max_dur}s)."
            )
        elif info.get("filesize_approx") and info["filesize_approx"] > effective_max_bytes:
            exceeds = True
            violation = "El tamaño estimado supera el límite configurado."

        resolution_label = (
            f"{best_width}x{best_height}"
            if best_width and best_height
            else (f"{best_height}p" if best_height else None)
        )

        return MediaMetadata(
            url=url,
            normalized_url=validation.normalized_url,
            provider=validation.provider,
            video_id=info.get("id") or validation.video_id,
            title=str(info.get("title") or "Vídeo sin título"),
            uploader=info.get("uploader") or info.get("channel"),
            duration_seconds=duration_int,
            thumbnail_url=info.get("thumbnail"),
            width=best_width,
            height=best_height,
            resolution_label=resolution_label,
            is_live=bool(info.get("is_live")) or validation.is_live_hint,
            formats=formats,
            audio=best_audio,
            exceeds_limits=exceeds,
            limit_violation_reason=violation,
            extraction_allowed=not exceeds,
        )

    def download_authorized_media(
        self,
        url: str,
        output_dir: Path,
        job_id: str,
        max_height: Optional[int] = None,
        max_duration_seconds: Optional[int] = None,
        max_filesize_mb: Optional[int] = None,
        progress_callback=None,
    ) -> Tuple[Path, MediaMetadata]:
        metadata = self.fetch_metadata(
            url=url,
            max_height=max_height,
            max_duration_seconds=max_duration_seconds,
            max_filesize_mb=max_filesize_mb,
        )
        if metadata.exceeds_limits:
            raise MediaSourceError(
                "LIMIT_EXCEEDED",
                metadata.limit_violation_reason or "El vídeo supera los límites configurados.",
                status_code=422,
            )
        if metadata.is_live:
            raise MediaSourceError(
                "LIVE_STREAM_REQUIRES_HLS_RECORDER",
                "Las transmisiones en vivo activas deben procesarse mediante grabación segmentada FFmpeg/HLS y no como descarga estática.",
                status_code=422,
            )

        output_dir.mkdir(parents=True, exist_ok=True)
        effective_height = max_height or self.settings.max_resolution_height
        effective_bytes = (max_filesize_mb or self.settings.max_filesize_mb) * 1024 * 1024
        out_template = str(output_dir / f"{job_id}.%(ext)s")

        def _hook(status: Dict[str, Any]):
            if progress_callback and status.get("status") == "downloading":
                total = status.get("total_bytes") or status.get("total_bytes_estimate") or 0
                downloaded = status.get("downloaded_bytes") or 0
                if total > 0:
                    progress_callback(min(0.85, (downloaded / total) * 0.85))

        ydl_opts = self._base_ydl_options()
        ydl_opts.update(
            {
                "format": f"bestvideo[height<={effective_height}][ext=mp4]+bestaudio[ext=m4a]/best[height<={effective_height}][ext=mp4]/best[height<={effective_height}]",
                "merge_output_format": "mp4",
                "outtmpl": out_template,
                "max_filesize": effective_bytes,
                "progress_hooks": [_hook],
                "overwrites": True,
            }
        )

        try:
            with YoutubeDL(ydl_opts) as ydl:
                info = ydl.extract_info(metadata.normalized_url, download=True)
                prepared = Path(ydl.prepare_filename(info))
                mp4_candidate = prepared.with_suffix(".mp4")
                final_path = mp4_candidate if mp4_candidate.exists() else prepared
        except (DownloadError, ExtractorError) as exc:
            raise self._map_ytdlp_error(exc) from exc
        except Exception as exc:
            raise MediaSourceError(
                "DOWNLOAD_FAILED",
                f"Error al extraer el medio autorizado: {exc}",
                status_code=500,
            ) from exc

        if not final_path.exists() or final_path.stat().st_size == 0:
            raise MediaSourceError(
                "EMPTY_OUTPUT",
                "El archivo multimedia descargado está vacío o no es compatible.",
                status_code=500,
            )

        return final_path, metadata

    def _base_ydl_options(self) -> Dict[str, Any]:
        # Strictly no DRM circumvention, no certificate bypass, no cookie/auth evasion.
        return {
            "quiet": True,
            "no_warnings": True,
            "noplaylist": True,
            "socket_timeout": self.settings.yt_dlp_socket_timeout,
            "retries": 2,
            "allow_unplayable_formats": False,
        }

    def _detect_provider(self, parsed, host: str) -> Tuple[SourceProvider, Optional[str], bool]:
        path = parsed.path or ""
        is_live = "/live/" in path.lower() or path.lower().endswith(".m3u8")

        if host in ("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be"):
            if host == "youtu.be":
                vid = path.strip("/").split("/")[0] or None
            elif path.startswith("/watch"):
                vid = parse_qs(parsed.query).get("v", [None])[0]
            elif path.startswith("/live/") or path.startswith("/shorts/"):
                parts = [p for p in path.split("/") if p]
                vid = parts[1] if len(parts) > 1 else None
            else:
                vid = parse_qs(parsed.query).get("v", [None])[0]
            return SourceProvider.YOUTUBE, vid, is_live

        if "vimeo.com" in host:
            vid = path.strip("/").split("/")[0] or None
            return SourceProvider.VIMEO, vid, is_live

        if "twitch.tv" in host:
            return SourceProvider.TWITCH, None, is_live

        if any(path.lower().endswith(ext) for ext in (".mp4", ".mov", ".webm", ".m3u8")):
            return SourceProvider.DIRECT_MEDIA, None, is_live

        return SourceProvider.OTHER, None, is_live

    def _is_private_or_local_host(self, host: str) -> bool:
        if host in ("localhost", "localhost.localdomain"):
            return True
        try:
            ip = ipaddress.ip_address(host)
            return ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved
        except ValueError:
            pass
        try:
            resolved = socket.gethostbyname(host)
            ip = ipaddress.ip_address(resolved)
            return ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved
        except socket.gaierror:
            return False

    def _map_ytdlp_error(self, exc: Exception) -> MediaSourceError:
        msg = str(exc)
        lower = msg.lower()
        if "private" in lower:
            return MediaSourceError("PRIVATE_VIDEO", "El vídeo es privado y no es accesible.", 403)
        if "unavailable" in lower or "removed" in lower or "deleted" in lower or "404" in lower:
            return MediaSourceError("VIDEO_UNAVAILABLE", "El vídeo fue eliminado o no está disponible.", 404)
        if "drm" in lower:
            return MediaSourceError("DRM_PROTECTED", "El vídeo tiene protección DRM.", 403)
        if "age" in lower or "sign in" in lower or "members-only" in lower or "403" in lower:
            return MediaSourceError(
                "RESTRICTED_VIDEO",
                "El contenido requiere autenticación o tiene restricciones de acceso.",
                403,
            )
        if "unsupported url" in lower or "no video formats" in lower:
            return MediaSourceError(
                "INCOMPATIBLE_SOURCE",
                "La URL o formato multimedia no es compatible.",
                422,
            )
        return MediaSourceError("EXTRACTION_FAILED", f"Error de extracción: {msg}", 422)
