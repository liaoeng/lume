package io.lume.framework.storage;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Local filesystem implementation of {@link FileStorage} for single-node or development deployments.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "lume.storage", name = "type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorage implements FileStorage {

    private final StorageProperties properties;
    private final StorageUrlSigner urlSigner;

    public LocalFileStorage(StorageProperties properties, Environment environment) {
        this.properties = properties;
        boolean devOrTest = environment != null && environment.matchesProfiles("dev", "test");
        if (!devOrTest && (properties.getSigningSecret() == null || properties.getSigningSecret().isBlank())) {
            throw new IllegalStateException(
                "lume.storage.signing-secret (LUME_STORAGE_SIGNING_SECRET) must be configured in production when lume.storage.type=local"
            );
        }
        this.urlSigner = new StorageUrlSigner(properties.getSigningSecret());
    }

    @Override
    public String providerName() {
        return "local";
    }

    @Override
    public StoredObject upload(String originalName, String contentType, InputStream inputStream, long size) {
        return upload(null, originalName, contentType, inputStream, size);
    }

    @Override
    public StoredObject upload(String folderPrefix, String originalName, String contentType, InputStream inputStream, long size) {
        String ext = extractExtension(originalName);
        LocalDate today = LocalDate.now();
        String safePrefix = sanitizeFolderPrefix(folderPrefix);
        String storageKey = "%s%d/%02d/%02d/%s%s".formatted(
            safePrefix.isEmpty() ? "" : safePrefix + "/",
            today.getYear(),
            today.getMonthValue(),
            today.getDayOfMonth(),
            UUID.randomUUID().toString().replace("-", ""),
            ext
        );
        Path target = resolveSafePath(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            return new StoredObject(storageKey, originalName, contentType, size, resolveUrl(storageKey));
        } catch (IOException ex) {
            log.error("Failed to save local file {}", storageKey, ex);
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "文件保存失败");
        }
    }

    @Override
    public InputStream download(String storageKey) {
        Path target = resolveSafePath(storageKey);
        if (!Files.isRegularFile(target)) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "文件不存在");
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "文件读取失败");
        }
    }

    @Override
    public void delete(String storageKey) {
        Path target = resolveSafePath(storageKey);
        if (!Files.isRegularFile(target)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "文件删除失败");
        }
    }

    @Override
    public String resolveUrl(String storageKey) {
        String base = properties.getPublicBaseUrl().replaceAll("/+$", "");
        return base + "/" + storageKey;
    }

    @Override
    public String resolveSignedUrl(String storageKey, Duration ttl) {
        if (StorageUrlSigner.isPublicKey(storageKey)) {
            return resolveUrl(storageKey);
        }
        Duration effectiveTtl = ttl != null && !ttl.isNegative() && !ttl.isZero()
            ? ttl
            : properties.resolvedSignedUrlTtl();
        long expires = Instant.now().plus(effectiveTtl).getEpochSecond();
        String sig = urlSigner.sign(storageKey, expires);
        return resolveUrl(storageKey) + "?expires=" + expires + "&sig=" + sig;
    }

    @Override
    public boolean verifySignedUrl(String storageKey, Long expiresEpochSeconds, String signature) {
        if (StorageUrlSigner.isPublicKey(storageKey)) {
            return true;
        }
        return urlSigner.verify(storageKey, expiresEpochSeconds, signature);
    }

    private static String sanitizeFolderPrefix(String folderPrefix) {
        if (folderPrefix == null || folderPrefix.isBlank()) {
            return "";
        }
        return folderPrefix.trim().replaceAll("[^a-zA-Z0-9_-]", "");
    }

    private Path resolveSafePath(String storageKey) {
        if (!StorageUrlSigner.isSafeStorageKey(storageKey)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "非法文件路径");
        }
        Path root = Path.of(properties.getLocalPath()).toAbsolutePath().normalize();
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "非法文件路径");
        }
        return resolved;
    }

    private static String extractExtension(String filename) {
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
