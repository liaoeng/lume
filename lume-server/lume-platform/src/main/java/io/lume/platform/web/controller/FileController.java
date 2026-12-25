package io.lume.platform.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.lume.framework.audit.AuditLog;
import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.application.FileApplicationService;
import io.lume.platform.web.dto.PlatformDtos.FileRecordResponse;
import io.lume.platform.web.dto.PlatformDtos.PresignedUrlResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;

@Tag(name = "Platform - Files", description = "文件存储管理")
@RestController
@RequestMapping("/api/v1/platform/files")
@RequiredArgsConstructor
public class FileController {

    private static final Set<String> SAFE_INLINE_TYPES = Set.of(
        "image/png",
        "image/jpeg",
        "image/gif",
        "image/webp",
        "image/avif"
    );

    private final FileApplicationService fileApplicationService;

    @Operation(summary = "分页查询文件记录")
    @SaCheckPermission("platform:file:list")
    @GetMapping
    public ApiResponse<PageResult<FileRecordResponse>> page(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) String keyword
    ) {
        return ApiResponse.ok(fileApplicationService.page(new PageQuery(page, pageSize), keyword));
    }

    @Operation(summary = "上传文件")
    @SaCheckPermission("platform:file:upload")
    @AuditLog(module = "platform", action = "upload_file")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<FileRecordResponse> upload(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(fileApplicationService.upload(file));
    }

    @Operation(summary = "上传个人头像（登录即可，仅限图片且 ≤5MB）")
    @AuditLog(module = "platform", action = "upload_avatar")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<FileRecordResponse> uploadAvatar(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(fileApplicationService.uploadAvatar(file));
    }

    @Operation(summary = "按 ID 下载文件")
    @SaCheckPermission("platform:file:list")
    @GetMapping("/{id}/download")
    public ResponseEntity<InputStreamResource> download(@PathVariable Long id) {
        var download = fileApplicationService.download(id);
        try {
            MediaType mediaType = parseMediaType(download.contentType());
            ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.originalName(), StandardCharsets.UTF_8)
                .build();
            return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(new InputStreamResource(download.inputStream()));
        } catch (RuntimeException ex) {
            try {
                download.inputStream().close();
            } catch (Exception ignored) {
            }
            throw ex;
        }
    }

    @Operation(summary = "签发短期临时访问链接（头像返回公开直链，私有文件返回限时签名链接）")
    @SaCheckPermission("platform:file:list")
    @GetMapping("/{id}/presigned-url")
    public ApiResponse<PresignedUrlResponse> presignedUrl(@PathVariable Long id) {
        return ApiResponse.ok(fileApplicationService.createPresignedUrl(id));
    }

    @Operation(summary = "按存储键直链访问文件（avatars/ 为公开头像，其余私有文件需携带有效签名）")
    @GetMapping("/raw/{*storageKey}")
    public ResponseEntity<InputStreamResource> raw(
        @PathVariable String storageKey,
        @RequestParam(required = false) Long expires,
        @RequestParam(required = false) String sig
    ) {
        String normalized = storageKey.startsWith("/") ? storageKey.substring(1) : storageKey;
        var download = fileApplicationService.downloadRaw(normalized, expires, sig);
        try {
            MediaType mediaType = parseMediaType(download.contentType());
            String mimeKey = (mediaType.getType() + "/" + mediaType.getSubtype()).toLowerCase(Locale.ROOT);
            boolean inlineSafe = SAFE_INLINE_TYPES.contains(mimeKey);

            CacheControl cacheControl = download.publicAsset()
                ? CacheControl.maxAge(Duration.ofDays(1)).cachePublic()
                : CacheControl.noStore().cachePrivate();

            ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .cacheControl(cacheControl)
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox");

            if (inlineSafe) {
                builder.contentType(mediaType);
            } else {
                ContentDisposition disposition = ContentDisposition.attachment()
                    .filename(download.originalName(), StandardCharsets.UTF_8)
                    .build();
                builder.contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString());
            }
            return builder.body(new InputStreamResource(download.inputStream()));
        } catch (RuntimeException ex) {
            try {
                download.inputStream().close();
            } catch (Exception ignored) {
            }
            throw ex;
        }
    }

    @Operation(summary = "删除文件")
    @SaCheckPermission("platform:file:delete")
    @AuditLog(module = "platform", action = "delete_file")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        fileApplicationService.delete(id);
        return ApiResponse.ok();
    }

    static MediaType parseMediaType(String value) {
        if (value == null || value.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            MediaType parsed = MediaType.parseMediaType(value);
            return parsed.isConcrete() ? parsed : MediaType.APPLICATION_OCTET_STREAM;
        } catch (IllegalArgumentException ex) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
