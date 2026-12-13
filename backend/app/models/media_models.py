from datetime import datetime, timezone
from enum import Enum
from typing import List, Optional
from pydantic import BaseModel, Field


class SourceProvider(str, Enum):
    YOUTUBE = "youtube"
    VIMEO = "vimeo"
    TWITCH = "twitch"
    DIRECT_MEDIA = "direct_media"
    OTHER = "other"
    UNKNOWN = "unknown"


class JobState(str, Enum):
    QUEUED = "QUEUED"
    VALIDATING = "VALIDATING"
    FETCHING_METADATA = "FETCHING_METADATA"
    DOWNLOADING = "DOWNLOADING"
    PREPARING_FFMPEG = "PREPARING_FFMPEG"
    READY_FOR_FFMPEG = "READY_FOR_FFMPEG"
    FAILED = "FAILED"
    REJECTED = "REJECTED"


class FormatOption(BaseModel):
    format_id: str
    ext: str
    resolution: Optional[str] = None
    width: Optional[int] = None
    height: Optional[int] = None
    fps: Optional[float] = None
    vcodec: Optional[str] = None
    acodec: Optional[str] = None
    filesize_bytes: Optional[int] = None
    has_video: bool = False
    has_audio: bool = False


class AudioTrackInfo(BaseModel):
    has_audio: bool = False
    codec: Optional[str] = None
    sample_rate_hz: Optional[int] = None
    bitrate_kbps: Optional[float] = None
    channels: Optional[int] = None
    language: Optional[str] = None


class MediaMetadata(BaseModel):
    url: str
    normalized_url: str
    provider: SourceProvider
    video_id: Optional[str] = None
    title: str
    uploader: Optional[str] = None
    duration_seconds: Optional[int] = None
    thumbnail_url: Optional[str] = None
    width: Optional[int] = None
    height: Optional[int] = None
    resolution_label: Optional[str] = None
    is_live: bool = False
    formats: List[FormatOption] = Field(default_factory=list)
    audio: AudioTrackInfo = Field(default_factory=AudioTrackInfo)
    exceeds_limits: bool = False
    limit_violation_reason: Optional[str] = None
    extraction_allowed: bool = True


class UrlValidationRequest(BaseModel):
    url: str = Field(..., min_length=4, max_length=2048)


class UrlValidationResponse(BaseModel):
    is_valid: bool
    normalized_url: str
    provider: SourceProvider
    video_id: Optional[str] = None
    is_live_hint: bool = False
    reason: str


class MetadataRequest(BaseModel):
    url: str = Field(..., min_length=4, max_length=2048)


class CreateDownloadJobRequest(BaseModel):
    url: str = Field(..., min_length=4, max_length=2048)
    user_authorized: bool = Field(
        default=False,
        description="User explicitly confirms ownership or legal authorization to process this media.",
    )
    max_height: Optional[int] = Field(default=None, ge=240, le=2160)
    max_duration_seconds: Optional[int] = Field(default=None, ge=5, le=14400)
    max_filesize_mb: Optional[int] = Field(default=None, ge=5, le=4096)


class DownloadJob(BaseModel):
    job_id: str
    source_url: str
    provider: SourceProvider
    state: JobState
    stage_label: str
    progress: float = Field(default=0.0, ge=0.0, le=1.0)
    metadata: Optional[MediaMetadata] = None
    prepared_media_path: Optional[str] = None
    ffmpeg_input_ready: bool = False
    filesize_bytes: Optional[int] = None
    error_code: Optional[str] = None
    error_message: Optional[str] = None
    created_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    updated_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
