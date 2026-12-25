package io.lume.platform.application;

import io.lume.framework.realtime.SseHub;
import io.lume.platform.web.dto.PlatformDtos.JvmMetrics;
import io.lume.platform.web.dto.PlatformDtos.RedisCommandStat;
import io.lume.platform.web.dto.PlatformDtos.RedisMetrics;
import io.lume.platform.web.dto.PlatformDtos.RuntimeOverviewResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

/**
 * Lightweight JVM, SSE, and Redis runtime overview replacing heavyweight Spring Boot Admin.
 */
@Service
@RequiredArgsConstructor
public class RuntimeMonitorApplicationService {

    private static final long BYTES_PER_MB = 1024L * 1024L;

    private final RedisConnectionFactory redisConnectionFactory;
    private final SseHub sseHub;

    public RuntimeOverviewResponse overview() {
        return new RuntimeOverviewResponse(collectJvm(), collectRedis(), sseHub.activeConnectionCount());
    }

    private JvmMetrics collectJvm() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long uptimeSeconds = ManagementFactory.getRuntimeMXBean().getUptime() / 1000L;
        int threads = ManagementFactory.getThreadMXBean().getThreadCount();
        return new JvmMetrics(
            System.getProperty("java.version", "unknown"),
            Runtime.getRuntime().availableProcessors(),
            uptimeSeconds,
            heap.getUsed() / BYTES_PER_MB,
            Math.max(0L, heap.getMax()) / BYTES_PER_MB,
            threads
        );
    }

    private RedisMetrics collectRedis() {
        try (RedisConnection conn = redisConnectionFactory.getConnection()) {
            Properties info = conn.serverCommands().info();
            Properties cmdStats = conn.serverCommands().info("commandstats");
            Long dbSize = conn.serverCommands().dbSize();

            String version = info != null ? info.getProperty("redis_version", "unknown") : "unknown";
            String mode = info != null ? info.getProperty("redis_mode", "standalone") : "standalone";
            String usedMem = info != null ? info.getProperty("used_memory_human", "0B") : "0B";
            long clients = parseLong(info != null ? info.getProperty("connected_clients") : null);
            long uptime = parseLong(info != null ? info.getProperty("uptime_in_seconds") : null);

            return new RedisMetrics(
                true,
                version,
                mode,
                usedMem,
                clients,
                dbSize == null ? 0L : dbSize,
                uptime,
                parseCommandStats(cmdStats)
            );
        } catch (Exception ignored) {
            return new RedisMetrics(false, "—", "—", "—", 0L, 0L, 0L, List.of());
        }
    }

    private static List<RedisCommandStat> parseCommandStats(Properties stats) {
        if (stats == null || stats.isEmpty()) {
            return List.of();
        }
        List<RedisCommandStat> list = new ArrayList<>();
        for (String name : stats.stringPropertyNames()) {
            if (!name.startsWith("cmdstat_")) {
                continue;
            }
            String command = name.substring("cmdstat_".length());
            String raw = stats.getProperty(name, "");
            long calls = 0L;
            double usecPerCall = 0.0;
            for (String part : raw.split(",")) {
                if (part.startsWith("calls=")) {
                    calls = parseLong(part.substring("calls=".length()));
                } else if (part.startsWith("usec_per_call=")) {
                    usecPerCall = parseDouble(part.substring("usec_per_call=".length()));
                }
            }
            list.add(new RedisCommandStat(command, calls, usecPerCall));
        }
        return list.stream()
            .sorted(Comparator.comparingLong(RedisCommandStat::calls).reversed())
            .limit(10)
            .toList();
    }

    private static long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private static double parseDouble(String value) {
        if (value == null || value.isBlank()) {
            return 0.0;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException ex) {
            return 0.0;
        }
    }
}
