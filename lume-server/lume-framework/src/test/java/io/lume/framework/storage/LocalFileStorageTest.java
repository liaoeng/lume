package io.lume.framework.storage;

import io.lume.framework.core.BizException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageTest {

    @TempDir
    Path tempDir;

    private static MockEnvironment devEnv() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");
        return env;
    }

    @Test
    void uploadDownloadAndDeleteLifecycle() throws Exception {
        StorageProperties props = new StorageProperties();
        props.setLocalPath(tempDir.toString());
        props.setPublicBaseUrl("/api/v1/platform/files/raw");
        LocalFileStorage storage = new LocalFileStorage(props, devEnv());

        byte[] content = "hello lume".getBytes(StandardCharsets.UTF_8);
        StoredObject stored = storage.upload("note.txt", "text/plain", new ByteArrayInputStream(content), content.length);

        assertThat(stored.storageKey()).endsWith(".txt");
        assertThat(stored.url()).isEqualTo("/api/v1/platform/files/raw/" + stored.storageKey());

        try (var in = storage.download(stored.storageKey())) {
            assertThat(in.readAllBytes()).isEqualTo(content);
        }

        storage.delete(stored.storageKey());
        assertThatThrownBy(() -> storage.download(stored.storageKey()))
            .isInstanceOf(BizException.class);
    }

    @Test
    void rejectsPathTraversalAttempts() {
        StorageProperties props = new StorageProperties();
        props.setLocalPath(tempDir.toString());
        LocalFileStorage storage = new LocalFileStorage(props, devEnv());

        assertThatThrownBy(() -> storage.download("../../etc/passwd"))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("非法文件路径");
    }

    @Test
    void signsPrivateFilesAndKeepsAvatarsPublic() {
        StorageProperties props = new StorageProperties();
        props.setLocalPath(tempDir.toString());
        props.setPublicBaseUrl("/api/v1/platform/files/raw");
        props.setSigningSecret("test-signing-secret");
        LocalFileStorage storage = new LocalFileStorage(props, devEnv());

        byte[] content = "hello".getBytes(StandardCharsets.UTF_8);
        StoredObject avatar = storage.upload("avatars", "avatar.png", "image/png", new ByteArrayInputStream(content), content.length);
        assertThat(avatar.storageKey()).startsWith("avatars/");
        assertThat(storage.resolveSignedUrl(avatar.storageKey(), Duration.ofMinutes(5))).isEqualTo(avatar.url());
        assertThat(storage.verifySignedUrl(avatar.storageKey(), null, null)).isTrue();

        StoredObject priv = storage.upload("secret.pdf", "application/pdf", new ByteArrayInputStream(content), content.length);
        assertThat(priv.storageKey()).doesNotStartWith("avatars/");
        assertThat(storage.verifySignedUrl(priv.storageKey(), null, null)).isFalse();

        String signedUrl = storage.resolveSignedUrl(priv.storageKey(), Duration.ofMinutes(5));
        URI uri = URI.create(signedUrl);
        String query = uri.getQuery();
        assertThat(query).contains("expires=").contains("sig=");

        long expires = Long.parseLong(query.split("&")[0].split("=")[1]);
        String sig = query.split("&")[1].split("=")[1];
        assertThat(storage.verifySignedUrl(priv.storageKey(), expires, sig)).isTrue();
        assertThat(storage.verifySignedUrl(priv.storageKey(), expires, sig + "tampered")).isFalse();
        assertThat(storage.verifySignedUrl(priv.storageKey(), Instant.now().minusSeconds(10).getEpochSecond(), sig)).isFalse();

        // Path traversal disguised under avatars/ must never bypass signature check or resolve private files
        String disguisedKey = "avatars/../" + priv.storageKey();
        assertThat(StorageUrlSigner.isPublicKey(disguisedKey)).isFalse();
        assertThat(storage.verifySignedUrl(disguisedKey, null, null)).isFalse();
        assertThatThrownBy(() -> storage.download(disguisedKey))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("非法文件路径");
    }

    @Test
    void rejectsMissingSigningSecretInProductionAndProxiesPrivateS3Avatars() {
        StorageProperties localProdProps = new StorageProperties();
        localProdProps.setLocalPath(tempDir.toString());
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        assertThatThrownBy(() -> new LocalFileStorage(localProdProps, prodEnv))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("LUME_STORAGE_SIGNING_SECRET");

        StorageProperties s3Props = new StorageProperties();
        s3Props.setType("s3");
        s3Props.setPublicBaseUrl("/api/v1/platform/files/raw");
        s3Props.getS3().setEndpoint("http://minio:9000");
        s3Props.getS3().setAccessKey("test-ak");
        s3Props.getS3().setSecretKey("test-sk");
        S3FileStorage s3Storage = new S3FileStorage(s3Props);
        try {
            assertThat(s3Storage.resolveUrl("avatars/2026/12/17/a.png"))
                .isEqualTo("/api/v1/platform/files/raw/avatars/2026/12/17/a.png");
        } finally {
            s3Storage.close();
        }
    }
}
