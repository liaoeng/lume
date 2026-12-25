package io.lume.framework.storage;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.http.ContentDisposition;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * S3-compatible object storage (MinIO, Cloudflare R2, Aliyun OSS S3, AWS S3).
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "lume.storage", name = "type", havingValue = "s3")
public class S3FileStorage implements FileStorage {

    private static final Set<String> SAFE_INLINE_CONTENT_TYPES = Set.of(
        "image/png",
        "image/jpeg",
        "image/gif",
        "image/webp",
        "image/avif"
    );

    private final StorageProperties properties;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    public S3FileStorage(StorageProperties properties) {
        this.properties = properties;
        var s3 = properties.getS3();
        if (s3.getAccessKey() == null || s3.getAccessKey().isBlank()
            || s3.getSecretKey() == null || s3.getSecretKey().isBlank()) {
            throw new IllegalStateException("lume.storage.s3.access-key and secret-key must be configured when lume.storage.type=s3");
        }
        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
            AwsBasicCredentials.create(s3.getAccessKey(), s3.getSecretKey())
        );
        boolean hasCustomEndpoint = s3.getEndpoint() != null && !s3.getEndpoint().isBlank();
        String effectivePresignEndpoint = (s3.getPresignEndpoint() != null && !s3.getPresignEndpoint().isBlank())
            ? s3.getPresignEndpoint()
            : s3.getEndpoint();
        boolean hasPresignEndpoint = effectivePresignEndpoint != null && !effectivePresignEndpoint.isBlank();
        boolean clientPathStyle = s3.getPathStyleAccess() != null ? s3.getPathStyleAccess() : hasCustomEndpoint;
        boolean presignPathStyle = s3.getPathStyleAccess() != null ? s3.getPathStyleAccess() : hasPresignEndpoint;
        Region region = Region.of(s3.getRegion());

        S3ClientBuilder builder = S3Client.builder()
            .region(region)
            .credentialsProvider(credentials)
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(clientPathStyle).build());
        S3Presigner.Builder presignerBuilder = S3Presigner.builder()
            .region(region)
            .credentialsProvider(credentials)
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(presignPathStyle).build());

        if (hasCustomEndpoint) {
            builder.endpointOverride(URI.create(s3.getEndpoint()));
        }
        if (hasPresignEndpoint) {
            presignerBuilder.endpointOverride(URI.create(effectivePresignEndpoint));
        }
        this.s3Client = builder.build();
        this.s3Presigner = presignerBuilder.build();
    }

    @Override
    public String providerName() {
        return "s3";
    }

    @Override
    public StoredObject upload(String originalName, String contentType, InputStream inputStream, long size) {
        return upload(null, originalName, contentType, inputStream, size);
    }

    @Override
    public StoredObject upload(String folderPrefix, String originalName, String contentType, InputStream inputStream, long size) {
        LocalDate today = LocalDate.now();
        String ext = extractSafeExtension(originalName);
        String safePrefix = folderPrefix == null ? "" : folderPrefix.trim().replaceAll("[^a-zA-Z0-9_-]", "");
        String storageKey = "%s%d/%02d/%02d/%s%s".formatted(
            safePrefix.isEmpty() ? "" : safePrefix + "/",
            today.getYear(), today.getMonthValue(), today.getDayOfMonth(),
            UUID.randomUUID().toString().replace("-", ""), ext
        );
        try {
            String normalizedType = contentType == null ? "application/octet-stream" : contentType.trim().toLowerCase(Locale.ROOT);
            boolean inlineSafe = SAFE_INLINE_CONTENT_TYPES.contains(normalizedType);
            PutObjectRequest.Builder requestBuilder = PutObjectRequest.builder()
                .bucket(properties.getS3().getBucket())
                .key(storageKey)
                .contentType(inlineSafe ? normalizedType : "application/octet-stream");
            if (!inlineSafe) {
                String safeFilename = (originalName == null || originalName.isBlank()) ? "download" : originalName;
                requestBuilder.contentDisposition(
                    ContentDisposition.attachment().filename(safeFilename, StandardCharsets.UTF_8).build().toString()
                );
            }
            s3Client.putObject(requestBuilder.build(), RequestBody.fromInputStream(inputStream, size));
            return new StoredObject(storageKey, originalName, inlineSafe ? normalizedType : "application/octet-stream", size, resolveUrl(storageKey));
        } catch (Exception ex) {
            log.error("Failed to upload object {} to S3 bucket {}", storageKey, properties.getS3().getBucket(), ex);
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "对象存储上传失败");
        }
    }

    @Override
    public InputStream download(String storageKey) {
        GetObjectRequest request = GetObjectRequest.builder()
            .bucket(properties.getS3().getBucket())
            .key(storageKey)
            .build();
        try {
            return s3Client.getObject(request);
        } catch (NoSuchKeyException ex) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "文件不存在");
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new BizException(CommonErrorCode.NOT_FOUND, "文件不存在");
            }
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "对象存储读取失败");
        }
    }

    @Override
    public void delete(String storageKey) {
        DeleteObjectRequest request = DeleteObjectRequest.builder()
            .bucket(properties.getS3().getBucket())
            .key(storageKey)
            .build();
        try {
            s3Client.deleteObject(request);
        } catch (S3Exception ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "对象存储删除失败");
        }
    }

    @Override
    public String resolveUrl(String storageKey) {
        var s3 = properties.getS3();
        String domain = s3.getPublicDomain();
        if (domain != null && !domain.isBlank()) {
            return domain.replaceAll("/+$", "") + "/" + storageKey;
        }
        if (StorageUrlSigner.isPublicKey(storageKey)) {
            String base = properties.getPublicBaseUrl().replaceAll("/+$", "");
            return base + "/" + storageKey;
        }
        String endpoint = s3.getEndpoint();
        if (endpoint != null && !endpoint.isBlank()) {
            return endpoint.replaceAll("/+$", "") + "/" + s3.getBucket() + "/" + storageKey;
        }
        return "https://%s.s3.%s.amazonaws.com/%s".formatted(s3.getBucket(), s3.getRegion(), storageKey);
    }

    @Override
    public String resolveSignedUrl(String storageKey, Duration ttl) {
        if (StorageUrlSigner.isPublicKey(storageKey)) {
            return resolveUrl(storageKey);
        }
        Duration effectiveTtl = ttl != null && !ttl.isNegative() && !ttl.isZero()
            ? ttl
            : properties.resolvedSignedUrlTtl();
        try {
            GetObjectRequest getReq = GetObjectRequest.builder()
                .bucket(properties.getS3().getBucket())
                .key(storageKey)
                .build();
            GetObjectPresignRequest presignReq = GetObjectPresignRequest.builder()
                .signatureDuration(effectiveTtl)
                .getObjectRequest(getReq)
                .build();
            return s3Presigner.presignGetObject(presignReq).url().toString();
        } catch (Exception ex) {
            log.error("Failed to generate presigned S3 URL for {}", storageKey, ex);
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "生成临时访问链接失败");
        }
    }

    @PreDestroy
    public void close() {
        s3Presigner.close();
        s3Client.close();
    }

    private static String extractSafeExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        String ext = filename.substring(dot).replaceAll("[^a-zA-Z0-9.]", "");
        return ext.length() > 1 && ext.length() <= 12 ? ext : "";
    }
}
