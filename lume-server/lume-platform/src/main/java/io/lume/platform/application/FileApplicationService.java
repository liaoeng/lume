package io.lume.platform.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.framework.security.SecurityContext;
import io.lume.framework.storage.AvatarReplacedEvent;
import io.lume.framework.storage.FileStorage;
import io.lume.framework.storage.StorageProperties;
import io.lume.framework.storage.StorageUrlSigner;
import io.lume.framework.storage.StoredObject;
import io.lume.platform.api.PlatformErrorCode;
import io.lume.platform.infrastructure.persistence.mapper.FileRecordMapper;
import io.lume.platform.infrastructure.persistence.po.FileRecordPO;
import io.lume.platform.web.dto.PlatformDtos.FileRecordResponse;
import io.lume.platform.web.dto.PlatformDtos.PresignedUrlResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * File metadata persistence and binary streaming service backed by {@link FileStorage}.
 * Performs object storage I/O outside long DB transactions and verifies avatar magic bytes.
 */
@Slf4j
@Service
public class FileApplicationService {

    private static final long MAX_AVATAR_BYTES = 5L * 1024L * 1024L;
    private static final int MAX_AVATAR_UPLOADS_PER_WINDOW = 10;
    private static final long AVATAR_RATE_WINDOW_SECONDS = 600L;
    private static final int MAX_LOCAL_RATE_ENTRIES = 10_000;
    private static final String AVATAR_RL_PREFIX = "lume:platform:avatar:rl:";
    private static final DefaultRedisScript<Long> AVATAR_RL_SCRIPT = new DefaultRedisScript<>(
        "local c = redis.call('INCR', KEYS[1]); " +
        "if c == 1 or redis.call('TTL', KEYS[1]) == -1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end; " +
        "return c",
        Long.class
    );
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_CONTENT_TYPE_LENGTH = 128;
    private static final Set<String> SAFE_RASTER_IMAGE_TYPES = Set.of(
        "image/png",
        "image/jpeg",
        "image/gif",
        "image/webp",
        "image/avif"
    );
    private static final Set<String> ACTIVE_CONTENT_TYPES = Set.of(
        "text/html",
        "application/xhtml+xml",
        "image/svg+xml",
        "text/javascript",
        "application/javascript",
        "application/x-javascript",
        "text/xml",
        "application/xml"
    );

    private static final String AVATAR_FOLDER_PREFIX = "avatars";
    private static final String RAW_URL_PREFIX = "/api/v1/platform/files/raw/";

    private final FileRecordMapper fileRecordMapper;
    private final FileStorage fileStorage;
    private final StorageProperties storageProperties;
    private final StringRedisTemplate redisTemplate;
    private final Map<Long, AvatarRateBucket> localAvatarBuckets = new ConcurrentHashMap<>();

    private record AvatarRateBucket(int count, Instant expiresAt) {
    }

    public FileApplicationService(
        FileRecordMapper fileRecordMapper,
        FileStorage fileStorage,
        StorageProperties storageProperties
    ) {
        this(fileRecordMapper, fileStorage, storageProperties, (StringRedisTemplate) null);
    }

    @Autowired
    public FileApplicationService(
        FileRecordMapper fileRecordMapper,
        FileStorage fileStorage,
        StorageProperties storageProperties,
        ObjectProvider<StringRedisTemplate> redisTemplateProvider
    ) {
        this(
            fileRecordMapper,
            fileStorage,
            storageProperties,
            redisTemplateProvider != null ? redisTemplateProvider.getIfAvailable() : null
        );
    }

    FileApplicationService(
        FileRecordMapper fileRecordMapper,
        FileStorage fileStorage,
        StorageProperties storageProperties,
        StringRedisTemplate redisTemplate
    ) {
        this.fileRecordMapper = fileRecordMapper;
        this.fileStorage = fileStorage;
        this.storageProperties = storageProperties;
        this.redisTemplate = redisTemplate;
    }

    public record FileDownload(String originalName, String contentType, InputStream inputStream, boolean publicAsset) {
    }

    private record VerifiedImage(String contentType, String extension) {
    }

    public PageResult<FileRecordResponse> page(PageQuery pageQuery, String keyword) {
        LambdaQueryWrapper<FileRecordPO> wrapper = new LambdaQueryWrapper<FileRecordPO>()
            .like(keyword != null && !keyword.isBlank(), FileRecordPO::getOriginalName, keyword)
            .orderByDesc(FileRecordPO::getCreatedAt);

        var page = fileRecordMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, this::toResponse);
    }

    public FileRecordResponse uploadAvatar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(PlatformErrorCode.FILE_EMPTY);
        }
        if (file.getSize() > MAX_AVATAR_BYTES) {
            throw new BizException(CommonErrorCode.PAYLOAD_TOO_LARGE, "头像大小不能超过 5MB");
        }
        enforceAvatarUploadRateLimit();
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BizException(PlatformErrorCode.FILE_EMPTY, "读取头像文件失败");
        }
        VerifiedImage verified = sniffSafeRasterImage(bytes);
        if (verified == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "头像仅支持有效的 PNG / JPG / WebP / GIF / AVIF 图片");
        }
        String safeName = "avatar" + verified.extension();
        return persistUploadedStream(AVATAR_FOLDER_PREFIX, safeName, verified.contentType(), new ByteArrayInputStream(bytes), bytes.length);
    }

    @EventListener
    public void onAvatarReplaced(AvatarReplacedEvent event) {
        if (event == null || event.userId() == null || event.oldAvatarUrl() == null) {
            return;
        }
        String oldKey = extractAvatarStorageKey(event.oldAvatarUrl());
        if (oldKey == null || oldKey.equals(extractAvatarStorageKey(event.newAvatarUrl()))) {
            return;
        }
        try {
            FileRecordPO oldRecord = fileRecordMapper.selectOne(new LambdaQueryWrapper<FileRecordPO>()
                .eq(FileRecordPO::getStorageKey, oldKey)
                .last("LIMIT 1"));
            if (oldRecord != null && Objects.equals(oldRecord.getCreatedBy(), event.userId())) {
                fileRecordMapper.deleteById(oldRecord.getId());
                deleteStorageQuietly(oldKey);
            }
        } catch (Exception ex) {
            log.warn("Failed to cleanup replaced avatar {}: {}", oldKey, ex.getMessage());
        }
    }

    private void enforceAvatarUploadRateLimit() {
        Long userId = SecurityContext.currentUserId();
        if (userId == null) {
            return;
        }
        if (redisTemplate != null) {
            try {
                Long count = redisTemplate.execute(
                    AVATAR_RL_SCRIPT,
                    List.of(AVATAR_RL_PREFIX + userId),
                    String.valueOf(AVATAR_RATE_WINDOW_SECONDS)
                );
                if (count != null && count > MAX_AVATAR_UPLOADS_PER_WINDOW) {
                    throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "头像上传过于频繁，请稍后再试");
                }
                return;
            } catch (BizException ex) {
                throw ex;
            } catch (Exception ignored) {
            }
        }
        Instant now = Instant.now();
        if (localAvatarBuckets.size() >= MAX_LOCAL_RATE_ENTRIES) {
            localAvatarBuckets.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
        }
        localAvatarBuckets.compute(userId, (k, existing) -> {
            if (existing == null || existing.expiresAt().isBefore(now)) {
                return new AvatarRateBucket(1, now.plusSeconds(AVATAR_RATE_WINDOW_SECONDS));
            }
            if (existing.count() >= MAX_AVATAR_UPLOADS_PER_WINDOW) {
                throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "头像上传过于频繁，请稍后再试");
            }
            return new AvatarRateBucket(existing.count() + 1, existing.expiresAt());
        });
    }

    private static String extractAvatarStorageKey(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        int queryIdx = trimmed.indexOf('?');
        if (queryIdx >= 0) {
            trimmed = trimmed.substring(0, queryIdx);
        }
        int rawIdx = trimmed.indexOf(RAW_URL_PREFIX);
        String candidate = rawIdx >= 0 ? trimmed.substring(rawIdx + RAW_URL_PREFIX.length()) : trimmed;
        return StorageUrlSigner.isPublicKey(candidate) ? candidate : null;
    }

    public FileRecordResponse upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(PlatformErrorCode.FILE_EMPTY);
        }
        String originalName = sanitizeFilename(file.getOriginalFilename());
        String declaredType = sanitizeContentType(file.getContentType());
        try (BufferedInputStream in = new BufferedInputStream(file.getInputStream())) {
            String safeContentType = resolveSafeUploadContentType(declaredType, in);
            return persistUploadedStream(null, originalName, safeContentType, in, file.getSize());
        } catch (IOException ex) {
            throw new BizException(PlatformErrorCode.FILE_EMPTY, "读取上传文件失败");
        }
    }

    public PresignedUrlResponse createPresignedUrl(Long id) {
        FileRecordPO po = fileRecordMapper.selectById(id);
        if (po == null) {
            throw new BizException(PlatformErrorCode.FILE_NOT_FOUND);
        }
        Duration ttl = storageProperties.resolvedSignedUrlTtl();
        String url = resolveAccessUrl(po.getStorageKey(), ttl);
        return new PresignedUrlResponse(url, OffsetDateTime.now().plus(ttl));
    }

    public FileDownload download(Long id) {
        FileRecordPO po = fileRecordMapper.selectById(id);
        if (po == null) {
            throw new BizException(PlatformErrorCode.FILE_NOT_FOUND);
        }
        InputStream stream = fileStorage.download(po.getStorageKey());
        return new FileDownload(sanitizeFilename(po.getOriginalName()), po.getContentType(), stream, StorageUrlSigner.isPublicKey(po.getStorageKey()));
    }

    public FileDownload downloadRaw(String storageKey, Long expires, String signature) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new BizException(PlatformErrorCode.FILE_NOT_FOUND);
        }
        boolean publicAsset = StorageUrlSigner.isPublicKey(storageKey);
        if (!publicAsset && !fileStorage.verifySignedUrl(storageKey, expires, signature)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "文件访问链接无效或已过期");
        }
        FileRecordPO po = fileRecordMapper.selectOne(new LambdaQueryWrapper<FileRecordPO>()
            .eq(FileRecordPO::getStorageKey, storageKey)
            .last("LIMIT 1"));
        if (po == null) {
            throw new BizException(PlatformErrorCode.FILE_NOT_FOUND);
        }
        InputStream stream = fileStorage.download(po.getStorageKey());
        String contentType = po.getContentType() != null ? po.getContentType() : "application/octet-stream";
        return new FileDownload(sanitizeFilename(po.getOriginalName()), contentType, stream, publicAsset);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        FileRecordPO po = fileRecordMapper.selectById(id);
        if (po == null) {
            throw new BizException(PlatformErrorCode.FILE_NOT_FOUND);
        }
        fileRecordMapper.deleteById(id);
        String storageKey = po.getStorageKey();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteStorageQuietly(storageKey);
                }
            });
        } else {
            deleteStorageQuietly(storageKey);
        }
    }

    private FileRecordResponse persistUploadedStream(
        String folderPrefix,
        String originalName,
        String contentType,
        InputStream in,
        long size
    ) {
        StoredObject stored = folderPrefix == null
            ? fileStorage.upload(originalName, contentType, in, size)
            : fileStorage.upload(folderPrefix, originalName, contentType, in, size);
        try {
            FileRecordPO po = new FileRecordPO();
            po.setStorageKey(stored.storageKey());
            po.setProvider(fileStorage.providerName());
            po.setOriginalName(originalName);
            po.setContentType(contentType);
            po.setFileSize(stored.size());
            po.setUrl(stored.url());
            fileRecordMapper.insert(po);
            return toResponse(po);
        } catch (RuntimeException ex) {
            deleteStorageQuietly(stored.storageKey());
            throw ex;
        }
    }

    private String resolveAccessUrl(String storageKey, Duration ttl) {
        if (StorageUrlSigner.isPublicKey(storageKey)) {
            return fileStorage.resolveUrl(storageKey);
        }
        return fileStorage.resolveSignedUrl(storageKey, ttl);
    }

    private void deleteStorageQuietly(String storageKey) {
        try {
            fileStorage.delete(storageKey);
        } catch (Exception ex) {
            log.warn("Failed to remove storage object {}: {}", storageKey, ex.getMessage());
        }
    }

    static VerifiedImage sniffSafeRasterImage(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
            && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return new VerifiedImage("image/png", ".png");
        }
        // JPEG: FF D8 FF followed by valid JPEG marker (>= 0xC0)
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF
            && (bytes[3] & 0xFF) >= 0xC0) {
            return new VerifiedImage("image/jpeg", ".jpg");
        }
        // GIF87a / GIF89a
        if (bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8'
            && (bytes[4] == '7' || bytes[4] == '9') && bytes[5] == 'a') {
            return new VerifiedImage("image/gif", ".gif");
        }
        // WebP: RIFF....WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
            && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return new VerifiedImage("image/webp", ".webp");
        }
        // AVIF: ....ftypavif / ftypavis
        if (bytes[4] == 'f' && bytes[5] == 't' && bytes[6] == 'y' && bytes[7] == 'p') {
            String brand = new String(bytes, 8, 4, StandardCharsets.US_ASCII);
            if ("avif".equals(brand) || "avis".equals(brand)) {
                return new VerifiedImage("image/avif", ".avif");
            }
        }
        return null;
    }

    private static String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            return "unnamed";
        }
        String name = raw.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\r\\n\\x00-\\x1F]", "").trim();
        if (name.isEmpty()) {
            return "unnamed";
        }
        return name.length() <= MAX_NAME_LENGTH ? name : name.substring(0, MAX_NAME_LENGTH);
    }

    static String resolveSafeUploadContentType(String declaredType, BufferedInputStream stream) throws IOException {
        String normalized = sanitizeContentType(declaredType);
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (ACTIVE_CONTENT_TYPES.contains(lower)) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        if (SAFE_RASTER_IMAGE_TYPES.contains(lower)) {
            stream.mark(16);
            byte[] header = new byte[16];
            int read = 0;
            while (read < header.length) {
                int n = stream.read(header, read, header.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            stream.reset();
            VerifiedImage verified = sniffSafeRasterImage(header);
            return verified != null ? verified.contentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        return normalized;
    }

    private static String sanitizeContentType(String raw) {
        if (raw == null || raw.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        String cleaned = raw.replaceAll("[\\r\\n\\x00-\\x1F]", "").trim();
        if (cleaned.isEmpty()) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        if (cleaned.length() > MAX_CONTENT_TYPE_LENGTH) {
            cleaned = cleaned.substring(0, MAX_CONTENT_TYPE_LENGTH);
        }
        try {
            MediaType parsed = MediaType.parseMediaType(cleaned);
            if (!parsed.isConcrete()) {
                return MediaType.APPLICATION_OCTET_STREAM_VALUE;
            }
            return (parsed.getType() + "/" + parsed.getSubtype()).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException ex) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
    }

    private FileRecordResponse toResponse(FileRecordPO po) {
        String accessUrl = po.getStorageKey() != null
            ? resolveAccessUrl(po.getStorageKey(), storageProperties.resolvedSignedUrlTtl())
            : po.getUrl();
        return new FileRecordResponse(
            po.getId(),
            po.getStorageKey(),
            po.getProvider(),
            po.getOriginalName(),
            po.getContentType(),
            po.getFileSize() == null ? 0L : po.getFileSize(),
            accessUrl != null ? accessUrl : po.getUrl(),
            po.getCreatedAt()
        );
    }
}
