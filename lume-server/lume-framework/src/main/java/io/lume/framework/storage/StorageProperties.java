package io.lume.framework.storage;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * File storage configuration supporting {@code local} and {@code s3} providers.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "lume.storage")
public class StorageProperties {

    private static final int MIN_EXPIRE_SECONDS = 60;
    private static final int MAX_EXPIRE_SECONDS = 86_400;

    private String type = "local";
    private String localPath = "./data/uploads";
    private String publicBaseUrl = "/api/v1/platform/files/raw";
    private String signingSecret;
    private int signedUrlExpireSeconds = 600;
    private S3 s3 = new S3();

    public Duration resolvedSignedUrlTtl() {
        int clamped = Math.max(MIN_EXPIRE_SECONDS, Math.min(signedUrlExpireSeconds, MAX_EXPIRE_SECONDS));
        return Duration.ofSeconds(clamped);
    }

    @Getter
    @Setter
    public static class S3 {
        private String endpoint;
        private String presignEndpoint;
        private String region = "us-east-1";
        private String bucket = "lume";
        private String accessKey;
        private String secretKey;
        private String publicDomain;
        private Boolean pathStyleAccess;
    }
}
