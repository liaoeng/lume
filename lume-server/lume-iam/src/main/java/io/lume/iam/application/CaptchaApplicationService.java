package io.lume.iam.application;

import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.security.SecurityProperties;
import io.lume.iam.api.IamErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/**
 * Zero-dependency raster PNG math captcha service (headless/Alpine safe) with per-IP rate limiting,
 * Redis storage, and bounded in-memory fallback.
 */
@Service
@RequiredArgsConstructor
public class CaptchaApplicationService {

    private static final String CAPTCHA_PREFIX = "lume:auth:captcha:";
    private static final String CAPTCHA_RL_PREFIX = "lume:auth:captcha:rl:";
    private static final String CAPTCHA_GLOBAL_KEY = "lume:auth:captcha:global";
    private static final Duration CAPTCHA_TTL = Duration.ofMinutes(2);
    private static final int MAX_IP_REQUESTS_PER_MIN = 30;
    private static final int MAX_REDIS_ACTIVE_ENTRIES = 50_000;
    private static final int MAX_FALLBACK_ENTRIES = 10_000;
    private static final int WIDTH = 128;
    private static final int HEIGHT = 40;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT = new DefaultRedisScript<>(
        "local c = redis.call('INCR', KEYS[1]); " +
        "if c == 1 or redis.call('TTL', KEYS[1]) == -1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end; " +
        "return c",
        Long.class
    );

    private static final Map<Character, int[]> FONT_5X7 = Map.ofEntries(
        Map.entry('0', new int[]{0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110}),
        Map.entry('1', new int[]{0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110}),
        Map.entry('2', new int[]{0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111}),
        Map.entry('3', new int[]{0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110}),
        Map.entry('4', new int[]{0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010}),
        Map.entry('5', new int[]{0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110}),
        Map.entry('6', new int[]{0b00110, 0b01000, 0b10000, 0b11110, 0b10001, 0b10001, 0b01110}),
        Map.entry('7', new int[]{0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000}),
        Map.entry('8', new int[]{0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110}),
        Map.entry('9', new int[]{0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00010, 0b01100}),
        Map.entry('+', new int[]{0b00000, 0b00100, 0b00100, 0b11111, 0b00100, 0b00100, 0b00000}),
        Map.entry('-', new int[]{0b00000, 0b00000, 0b00000, 0b11111, 0b00000, 0b00000, 0b00000}),
        Map.entry('=', new int[]{0b00000, 0b00000, 0b11111, 0b00000, 0b11111, 0b00000, 0b00000}),
        Map.entry('?', new int[]{0b01110, 0b10001, 0b00001, 0b00110, 0b00100, 0b00000, 0b00100})
    );

    private final SecurityProperties securityProperties;
    private final StringRedisTemplate redisTemplate;
    private final Map<String, LocalEntry> fallbackStore = new ConcurrentHashMap<>();
    private final Map<String, LocalRateBucket> localRateBuckets = new ConcurrentHashMap<>();

    public record CaptchaPayload(boolean enabled, String captchaKey, String imageDataUri) {
    }

    private record LocalEntry(String answer, Instant expiresAt) {
    }

    private record LocalRateBucket(int count, Instant expiresAt) {
    }

    public CaptchaPayload generate() {
        return generate("unknown");
    }

    public CaptchaPayload generate(String clientIp) {
        if (!securityProperties.isCaptchaEnabled()) {
            return new CaptchaPayload(false, null, null);
        }
        enforceRateLimit(clientIp);

        int a = 2 + RANDOM.nextInt(15);
        int b = 1 + RANDOM.nextInt(9);
        boolean add = RANDOM.nextBoolean();
        if (!add && a < b) {
            int tmp = a;
            a = b;
            b = tmp;
        }
        String expression = add ? "%d+%d=?".formatted(a, b) : "%d-%d=?".formatted(a, b);
        String answer = String.valueOf(add ? a + b : a - b);
        String key = UUID.randomUUID().toString().replace("-", "");

        storeAnswer(key, answer);
        return new CaptchaPayload(true, key, renderPngDataUri(expression));
    }

    public void verifyIfEnabled(String captchaKey, String captchaCode) {
        if (!securityProperties.isCaptchaEnabled()) {
            return;
        }
        if (captchaKey == null || captchaKey.isBlank() || captchaCode == null || captchaCode.isBlank()) {
            throw new BizException(IamErrorCode.INVALID_CAPTCHA);
        }
        String expected = consumeAnswer(captchaKey.trim());
        if (expected == null || !expected.equalsIgnoreCase(captchaCode.trim())) {
            throw new BizException(IamErrorCode.INVALID_CAPTCHA);
        }
    }

    private void enforceRateLimit(String clientIp) {
        String ipKey = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        try {
            Long ipCount = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                List.of(CAPTCHA_RL_PREFIX + ipKey),
                "60"
            );
            if (ipCount != null && ipCount > MAX_IP_REQUESTS_PER_MIN) {
                throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "验证码请求过于频繁，请稍后重试");
            }
            Long globalCount = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                List.of(CAPTCHA_GLOBAL_KEY),
                String.valueOf(CAPTCHA_TTL.toSeconds())
            );
            if (globalCount != null && globalCount > MAX_REDIS_ACTIVE_ENTRIES) {
                throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "验证码服务繁忙，请稍后重试");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ignored) {
            enforceLocalRateLimit(ipKey);
        }
    }

    private void enforceLocalRateLimit(String ipKey) {
        Instant now = Instant.now();
        if (localRateBuckets.size() >= MAX_FALLBACK_ENTRIES) {
            localRateBuckets.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
        }
        localRateBuckets.compute(ipKey, (k, existing) -> {
            if (existing == null || existing.expiresAt().isBefore(now)) {
                return new LocalRateBucket(1, now.plusSeconds(60));
            }
            if (existing.count() >= MAX_IP_REQUESTS_PER_MIN) {
                throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "验证码请求过于频繁，请稍后重试");
            }
            return new LocalRateBucket(existing.count() + 1, existing.expiresAt());
        });
    }

    private void storeAnswer(String key, String answer) {
        try {
            redisTemplate.opsForValue().set(CAPTCHA_PREFIX + key, answer, CAPTCHA_TTL);
        } catch (Exception ignored) {
            cleanupExpired();
            if (fallbackStore.size() >= MAX_FALLBACK_ENTRIES) {
                throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "验证码请求过于频繁，请稍后重试");
            }
            fallbackStore.put(key, new LocalEntry(answer, Instant.now().plus(CAPTCHA_TTL)));
        }
    }

    private String consumeAnswer(String key) {
        try {
            return redisTemplate.opsForValue().getAndDelete(CAPTCHA_PREFIX + key);
        } catch (Exception ignored) {
            LocalEntry entry = fallbackStore.remove(key);
            if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
                return null;
            }
            return entry.answer();
        }
    }

    private void cleanupExpired() {
        Instant now = Instant.now();
        fallbackStore.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
    }

    private static String renderPngDataUri(String expression) {
        byte[] rgb = new byte[WIDTH * HEIGHT * 3];
        // Soft gradient background
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int r = 244 - (x * 12) / WIDTH + RANDOM.nextInt(5) - 2;
                int g = 238 - (y * 10) / HEIGHT + RANDOM.nextInt(5) - 2;
                int b = 228 + (x * 16) / WIDTH + RANDOM.nextInt(5) - 2;
                setPixel(rgb, x, y, clampByte(r), clampByte(g), clampByte(b));
            }
        }

        // Background interference lines
        for (int i = 0; i < 4; i++) {
            int x0 = RANDOM.nextInt(WIDTH / 3);
            int y0 = 4 + RANDOM.nextInt(HEIGHT - 8);
            int x1 = WIDTH / 2 + RANDOM.nextInt(WIDTH / 2);
            int y1 = 4 + RANDOM.nextInt(HEIGHT - 8);
            int lr = 160 + RANDOM.nextInt(45);
            int lg = 140 + RANDOM.nextInt(55);
            int lb = 145 + RANDOM.nextInt(55);
            drawLine(rgb, x0, y0, x1, y1, lr, lg, lb);
        }

        // Render expression glyphs with per-character jitter, shear, and wave distortion
        int len = expression.length();
        int cellWidth = Math.max(13, (WIDTH - 16) / Math.max(1, len));
        int startX = Math.max(6, (WIDTH - len * cellWidth) / 2);
        double phase = RANDOM.nextDouble() * Math.PI * 2;
        for (int i = 0; i < len; i++) {
            char ch = expression.charAt(i);
            int[] glyph = FONT_5X7.get(ch);
            if (glyph == null) {
                continue;
            }
            int gx = startX + i * cellWidth + RANDOM.nextInt(3) - 1;
            int gy = 10 + RANDOM.nextInt(7) - 3;
            double shear = (RANDOM.nextDouble() - 0.5) * 0.35;
            int cr = 32 + RANDOM.nextInt(30);
            int cg = 35 + RANDOM.nextInt(30);
            int cb = 44 + RANDOM.nextInt(40);
            drawGlyph(rgb, glyph, gx, gy, shear, phase + i * 0.7, cr, cg, cb);
        }

        // Subtle noise speckles
        for (int i = 0; i < 36; i++) {
            int sx = RANDOM.nextInt(WIDTH);
            int sy = RANDOM.nextInt(HEIGHT);
            setPixel(rgb, sx, sy, 145 + RANDOM.nextInt(50), 135 + RANDOM.nextInt(50), 150 + RANDOM.nextInt(50));
        }

        byte[] png = encodePng(rgb, WIDTH, HEIGHT);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
    }

    private static void drawGlyph(
        byte[] rgb,
        int[] glyph,
        int baseX,
        int baseY,
        double shear,
        double wavePhase,
        int r,
        int g,
        int b
    ) {
        for (int row = 0; row < 7; row++) {
            int bits = glyph[row];
            for (int col = 0; col < 5; col++) {
                if (((bits >> (4 - col)) & 1) == 0) {
                    continue;
                }
                int px = baseX + col * 2 + (int) Math.round((row - 3) * shear * 2.0);
                int py = baseY + row * 3 + (int) Math.round(Math.sin(wavePhase + col * 0.6) * 1.4);
                for (int dy = 0; dy < 3; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        setPixel(rgb, px + dx, py + dy, r, g, b);
                    }
                }
            }
        }
    }

    private static void drawLine(byte[] rgb, int x0, int y0, int x1, int y1, int r, int g, int b) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps == 0) {
            setPixel(rgb, x0, y0, r, g, b);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int x = x0 + (x1 - x0) * i / steps;
            int y = y0 + (y1 - y0) * i / steps;
            setPixel(rgb, x, y, r, g, b);
        }
    }

    private static void setPixel(byte[] rgb, int x, int y, int r, int g, int b) {
        if (x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) {
            return;
        }
        int idx = (y * WIDTH + x) * 3;
        rgb[idx] = (byte) r;
        rgb[idx + 1] = (byte) g;
        rgb[idx + 2] = (byte) b;
    }

    private static int clampByte(int val) {
        return Math.max(0, Math.min(255, val));
    }

    private static byte[] encodePng(byte[] rgb, int width, int height) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
            out.write(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});

            ByteArrayOutputStream ihdr = new ByteArrayOutputStream(13);
            writeInt(ihdr, width);
            writeInt(ihdr, height);
            ihdr.write(8); // bit depth
            ihdr.write(2); // color type RGB
            ihdr.write(0); // compression
            ihdr.write(0); // filter
            ihdr.write(0); // interlace
            writeChunk(out, "IHDR", ihdr.toByteArray());

            ByteArrayOutputStream idatRaw = new ByteArrayOutputStream();
            try (DeflaterOutputStream deflater = new DeflaterOutputStream(idatRaw)) {
                byte[] scanline = new byte[1 + width * 3];
                for (int y = 0; y < height; y++) {
                    scanline[0] = 0;
                    System.arraycopy(rgb, y * width * 3, scanline, 1, width * 3);
                    deflater.write(scanline);
                }
            }
            writeChunk(out, "IDAT", idatRaw.toByteArray());
            writeChunk(out, "IEND", new byte[0]);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode captcha PNG", ex);
        }
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        writeInt(out, data.length);
        byte[] typeBytes = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.write(typeBytes);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        writeInt(out, (int) crc.getValue());
    }

    private static void writeInt(ByteArrayOutputStream out, int v) {
        out.write((v >>> 24) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write(v & 0xFF);
    }
}
