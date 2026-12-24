# File Upload Service

[![CI](https://github.com/tigerhunyawr-droid/file-upload-service/actions/workflows/ci.yml/badge.svg)](https://github.com/tigerhunyawr-droid/file-upload-service/actions/workflows/ci.yml)
[![Java 17](https://img.shields.io/badge/Java-17-orange)](https://openjdk.org/projects/jdk/17/)
[![Spring Boot 3.3.5](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen)](https://spring.io/projects/spring-boot)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Production-ready file upload service built with **Java 17 + Spring Boot 3.3.5**.
Upload images and documents with strict validation, automatic image
compression and thumbnails, and share them through signed, time-limited
download links — no login, no public URLs that last forever.

> Day 4 of the [30-day advanced portfolio challenge](https://github.com/tigerhunyawr-droid) — one production-grade repo per day, Java + Spring Boot + React.

---

## What it does

| Feature | How it works |
|---|---|
| **Validated uploads** | Extension + content-type whitelist, per-file size limit, and magic-byte sniffing — a renamed `malware.exe` is caught even when it claims to be a PNG |
| **Image compression** | JPEGs re-encoded at 0.8 quality, images downscaled to 1600 px longest side (pure JDK ImageIO, no native deps) |
| **Thumbnails** | Every decodable image gets a 200 px thumbnail; GIFs keep their animation, WebP is stored as-is |
| **Secure download links** | HMAC-SHA256 signed tokens, expiry enforced, tampered links rejected — a file id alone never downloads anything |
| **Metadata & search** | Size, SHA-256, dimensions, compression savings, download count; list newest-first, filter by content type |
| **Rate limiting** | 20 uploads/minute per IP on the upload endpoint (429 with RFC 7807 body when exceeded) |
| **Clean errors** | Every error is an RFC 7807 Problem Detail: same shape, always |

## API

Base URL: `http://localhost:8080` · Interactive docs: `/swagger-ui.html`

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/v1/files` | Upload one file (`multipart/form-data`, field `file`) |
| `GET` | `/api/v1/files` | List files, newest first (`?contentType=image/&page=0&size=20`) |
| `GET` | `/api/v1/files/{id}` | One file's metadata |
| `POST` | `/api/v1/files/{id}/download-link` | Mint a signed link (`?ttlSeconds=3600`, default 24 h, max 7 days) |
| `GET` | `/api/v1/files/{id}/thumbnail` | The file's thumbnail (404 for non-images) |
| `DELETE` | `/api/v1/files/{id}` | Delete metadata + bytes from disk |
| `GET` | `/d/{token}` | Download through a signed link |

### Upload a file

```bash
curl -X POST http://localhost:8080/api/v1/files \
  -F "file=@photo.jpg"
```

```json
{
  "id": "9f2c1a10-7e4b-4c9a-9a1d-2b3c4d5e6f70",
  "originalFilename": "photo.jpg",
  "contentType": "image/jpeg",
  "sizeBytes": 184320,
  "originalSizeBytes": 2457600,
  "compressed": true,
  "bytesSaved": 2273280,
  "sha256": "3a7bd3e2360a3d29eea436fcfb7e44c735d117c324a5d4c5f8f9e8d7c6b5a49",
  "uploadedAt": "2026-12-24T07:00:00Z",
  "width": 1600,
  "height": 900,
  "hasThumbnail": true,
  "downloadUrl": "http://localhost:8080/d/OWYyYzFhMTAtN2U0Yi00YzlhLTlhMWQtMmIzYzRkNWU2ZjcwLjE3NjY1NzkyMDA.xxx",
  "downloadUrlExpiresAt": "2026-12-25T07:00:00Z"
}
```

### Download with the signed link

```bash
curl -O "http://localhost:8080/d/OWYyYzFhMTAtN2U0Yi00YzlhLTlhMWQtMmIzYzRkNWU2ZjcwLjE3NjY1NzkyMDA.xxx"
```

### List images only

```bash
curl "http://localhost:8080/api/v1/files?contentType=image/&size=10"
```

### Mint a short-lived link

```bash
curl -X POST "http://localhost:8080/api/v1/files/9f2c1a10-7e4b-4c9a-9a1d-2b3c4d5e6f70/download-link?ttlSeconds=600"
```

### Error shape (RFC 7807)

```json
{
  "type": "https://github.com/tigerhunyawr-droid/file-upload-service#error-responses",
  "title": "Invalid file",
  "status": 400,
  "detail": "Extension '.exe' is not allowed. Allowed extensions are: [png, jpg, jpeg, gif, webp, pdf, txt, csv, md, docx, xlsx].",
  "instance": "/api/v1/files"
}
```

| Status | When |
|---|---|
| `400` | Empty file, disallowed type, spoofed content, bad parameters |
| `403` | Tampered download link |
| `404` | Unknown file id / thumbnail / path |
| `410` | Expired download link |
| `413` | File over the size limit |
| `429` | More than 20 uploads/minute from one IP |

## Allowed file types

Images: `png`, `jpg`, `jpeg`, `gif`, `webp` · Documents: `pdf`, `txt`, `csv`,
`md`, `docx`, `xlsx`. Max file size: **10 MB** by default.

## Run it

### Requirements

- Java 17+
- Maven 3.9+ (or the wrapper-free `mvn` on your machine)
- Docker + Docker Compose for the Postgres setup (optional for local dev)

### Local (H2 in-memory database)

```bash
git clone https://github.com/tigerhunyawr-droid/file-upload-service.git
cd file-upload-service
mvn spring-boot:run
```

The API is at `http://localhost:8080`, Swagger UI at
`http://localhost:8080/swagger-ui.html`. Uploaded files land in `./uploads/`.

### Docker (Postgres + app)

```bash
docker compose up --build
```

### Configuration

| Property | Default | Description |
|---|---|---|
| `fileupload.storage-dir` | `./uploads` | Where files are stored on disk |
| `fileupload.base-url` | `http://localhost:8080` | Base URL used in download links |
| `fileupload.max-file-size` | `10485760` (10 MB) | Per-file limit in bytes |
| `fileupload.image-max-dimension` | `1600` | Longest side after downscaling (px) |
| `fileupload.jpeg-quality` | `0.8` | JPEG quality when recompressing |
| `fileupload.thumbnail-size` | `200` | Longest side of thumbnails (px) |
| `fileupload.download-link-ttl-seconds` | `86400` (24 h) | Default signed-link lifetime |
| `fileupload.download-link-max-ttl-seconds` | `604800` (7 days) | Maximum signed-link lifetime |
| `fileupload.link-secret` | dev placeholder | **Set `FILEUPLOAD_LINK_SECRET` in production** |
| `fileupload.rate-limit-per-minute` | `20` | Uploads per IP per minute |
| `fileupload.rate-limit-enabled` | `true` | Set `false` to disable rate limiting |

Every value also reads from the environment (`FILEUPLOAD_STORAGE_DIR`,
`FILEUPLOAD_BASE_URL`, `FILEUPLOAD_LINK_SECRET`, ...).

## Architecture

```
com.taimoor.fileupload
├── FileUploadApplication.java      # Boot entry point
├── config
│   ├── FileUploadProperties.java   # All limits in one @ConfigurationProperties
│   ├── OpenApiConfig.java          # Swagger metadata
│   └── UploadRateLimitFilter.java  # Per-IP fixed-window limiter (429 JSON)
├── controller
│   ├── FileController.java         # Upload / list / metadata / links / delete
│   └── DownloadController.java     # Signed-link downloads (/d/{token})
├── service
│   ├── FileService.java            # Orchestration: validate → store → compress → index
│   ├── FileValidationService.java  # Whitelist, size, magic-byte checks
│   ├── FileStorageService.java     # UUID-named disk storage, SHA-256
│   ├── ImageProcessingService.java # JDK ImageIO compression + thumbnails
│   └── DownloadLinkService.java    # HMAC-SHA256 signed, expiring tokens
├── model / repository              # StoredFile entity + Spring Data JPA
├── dto                             # UploadResponse, FileMetadataResponse, ...
└── exception                       # RFC 7807 ProblemDetail handler
```

**Why files live under UUID names:** the uploader's filename is metadata
only and is never used as a path, so directory traversal (`../../etc/passwd`)
is impossible by construction. Downloads are served with the sanitised
original name in `Content-Disposition`.

**Why links are signed:** a file id is guessable (UUIDs are not secrets, and
ids appear in list responses). The HMAC signature is what authorises a
download, and the expiry is what bounds it — a leaked link dies on its own.

## Tests

```bash
mvn test
```

74 tests: unit tests for validation, storage, image processing and signed
links; service tests against H2 + real disk storage; MockMvc integration
tests for every endpoint including the 400/403/404/410/413/429 error paths.

## License

MIT — see [LICENSE](LICENSE).
