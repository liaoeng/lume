package io.lume.framework.web;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/**
 * Shared HTTP servlet request helpers.
 */
public final class HttpRequestUtils {

    private static final int MAX_IP_LENGTH = 64;
    private static final List<CidrRange> DEFAULT_TRUSTED_PROXIES = parseCidrs(List.of(
        "127.0.0.0/8",
        "::1/128",
        "172.16.0.0/12"
    ));
    private static volatile List<CidrRange> trustedProxies = DEFAULT_TRUSTED_PROXIES;

    private HttpRequestUtils() {
    }

    public static void configureTrustedProxies(List<String> cidrs) {
        if (cidrs == null || cidrs.isEmpty()) {
            trustedProxies = DEFAULT_TRUSTED_PROXIES;
            return;
        }
        List<CidrRange> parsed = parseCidrs(cidrs);
        trustedProxies = parsed.isEmpty() ? DEFAULT_TRUSTED_PROXIES : List.copyOf(parsed);
    }

    /**
     * Resolves a sanitized originating client IP (max 64 chars) without performing DNS lookups.
     * Forwarding headers ({@code X-Forwarded-For}, {@code X-Real-IP}) are honored ONLY when the direct TCP
     * peer ({@link HttpServletRequest#getRemoteAddr()}) matches configured trusted proxy CIDRs.
     * All {@code X-Forwarded-For} header instances are read in order and scanned from right to left to
     * pick the rightmost non-proxy literal IP.
     */
    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        String remote = sanitizeIp(request.getRemoteAddr());
        if (isTrustedProxy(remote)) {
            List<String> candidates = collectForwardedForCandidates(request);
            if (!candidates.isEmpty()) {
                String rightmostValid = null;
                for (int i = candidates.size() - 1; i >= 0; i--) {
                    String candidate = candidates.get(i);
                    if (!isValidIpLiteral(candidate)) {
                        continue;
                    }
                    if (rightmostValid == null) {
                        rightmostValid = candidate;
                    }
                    if (!isTrustedProxy(candidate)) {
                        return candidate;
                    }
                }
                if (rightmostValid != null) {
                    return rightmostValid;
                }
            }
            String realIp = request.getHeader("X-Real-IP");
            if (realIp != null) {
                String trimmed = realIp.trim();
                if (isValidIpLiteral(trimmed)) {
                    return trimmed;
                }
            }
        }
        return remote;
    }

    private static List<String> collectForwardedForCandidates(HttpServletRequest request) {
        Enumeration<String> headerValues = request.getHeaders("X-Forwarded-For");
        if (headerValues == null) {
            return List.of();
        }
        List<String> parts = new ArrayList<>();
        while (headerValues.hasMoreElements()) {
            String header = headerValues.nextElement();
            if (header == null || header.isBlank()) {
                continue;
            }
            for (String token : header.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) {
                    parts.add(trimmed);
                }
            }
        }
        return parts;
    }

    static boolean isValidIpLiteral(String ip) {
        return parseIpLiteral(ip) != null;
    }

    static boolean isTrustedProxy(String ip) {
        InetAddress addr = parseIpLiteral(ip);
        if (addr == null) {
            return false;
        }
        byte[] bytes = addr.getAddress();
        for (CidrRange range : trustedProxies) {
            if (range.matches(bytes)) {
                return true;
            }
        }
        return false;
    }

    private static List<CidrRange> parseCidrs(List<String> cidrs) {
        List<CidrRange> result = new ArrayList<>();
        for (String raw : cidrs) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            CidrRange parsed = CidrRange.parse(raw.trim());
            if (parsed != null) {
                result.add(parsed);
            }
        }
        return result;
    }

    private record CidrRange(byte[] networkBytes, int prefixLength) {
        static CidrRange parse(String raw) {
            int slash = raw.indexOf('/');
            String ipPart = slash >= 0 ? raw.substring(0, slash).trim() : raw;
            InetAddress addr = parseIpLiteral(ipPart);
            if (addr == null) {
                return null;
            }
            byte[] bytes = addr.getAddress();
            int maxBits = bytes.length * 8;
            int prefix = maxBits;
            if (slash >= 0) {
                try {
                    prefix = Integer.parseInt(raw.substring(slash + 1).trim());
                } catch (NumberFormatException ex) {
                    return null;
                }
                if (prefix < 0 || prefix > maxBits) {
                    return null;
                }
            }
            return new CidrRange(bytes, prefix);
        }

        boolean matches(byte[] candidate) {
            if (candidate == null || candidate.length != networkBytes.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            int remainingBits = prefixLength % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (candidate[i] != networkBytes[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                return (candidate[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
            }
            return true;
        }
    }

    /**
     * Pure in-memory IPv4/IPv6 numeric literal parser (never triggers DNS resolution).
     */
    static InetAddress parseIpLiteral(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_IP_LENGTH) {
            return null;
        }
        String ip = raw.trim();
        int zoneIdx = ip.indexOf('%');
        if (zoneIdx >= 0) {
            ip = ip.substring(0, zoneIdx);
        }
        byte[] bytes = ip.indexOf(':') >= 0 ? parseIpv6Bytes(ip) : parseIpv4Bytes(ip);
        if (bytes == null) {
            return null;
        }
        try {
            return InetAddress.getByAddress(bytes);
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private static byte[] parseIpv4Bytes(String ip) {
        String[] parts = ip.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 3) {
                return null;
            }
            if (part.length() > 1 && part.charAt(0) == '0') {
                return null;
            }
            int value = 0;
            for (int j = 0; j < part.length(); j++) {
                char ch = part.charAt(j);
                if (ch < '0' || ch > '9') {
                    return null;
                }
                value = value * 10 + (ch - '0');
            }
            if (value > 255) {
                return null;
            }
            bytes[i] = (byte) value;
        }
        return bytes;
    }

    private static byte[] parseIpv6Bytes(String ip) {
        if (ip.isEmpty() || ip.contains(":::")) {
            return null;
        }
        String work = ip;
        byte[] embeddedIpv4 = null;
        int lastColon = work.lastIndexOf(':');
        if (work.indexOf('.') >= 0) {
            if (lastColon < 0) {
                return null;
            }
            embeddedIpv4 = parseIpv4Bytes(work.substring(lastColon + 1));
            if (embeddedIpv4 == null) {
                return null;
            }
            work = work.substring(0, lastColon);
            if (work.endsWith(":")) {
                work = work + ":";
            }
        }

        int totalHextets = embeddedIpv4 != null ? 6 : 8;
        int doubleColon = work.indexOf("::");
        if (doubleColon >= 0 && work.indexOf("::", doubleColon + 2) >= 0) {
            return null;
        }

        String[] leftParts;
        String[] rightParts;
        if (doubleColon >= 0) {
            String left = work.substring(0, doubleColon);
            String right = work.substring(doubleColon + 2);
            leftParts = left.isEmpty() ? new String[0] : left.split(":", -1);
            rightParts = right.isEmpty() ? new String[0] : right.split(":", -1);
            if (leftParts.length + rightParts.length >= totalHextets) {
                return null;
            }
        } else {
            leftParts = work.split(":", -1);
            rightParts = new String[0];
            if (leftParts.length != totalHextets) {
                return null;
            }
        }

        byte[] bytes = new byte[16];
        int offset = 0;
        for (String part : leftParts) {
            int val = parseHexGroup(part);
            if (val < 0) {
                return null;
            }
            bytes[offset++] = (byte) ((val >> 8) & 0xFF);
            bytes[offset++] = (byte) (val & 0xFF);
        }

        int zeroGroups = totalHextets - leftParts.length - rightParts.length;
        offset += zeroGroups * 2;

        for (String part : rightParts) {
            int val = parseHexGroup(part);
            if (val < 0) {
                return null;
            }
            bytes[offset++] = (byte) ((val >> 8) & 0xFF);
            bytes[offset++] = (byte) (val & 0xFF);
        }

        if (embeddedIpv4 != null) {
            System.arraycopy(embeddedIpv4, 0, bytes, 12, 4);
        }
        return bytes;
    }

    private static int parseHexGroup(String group) {
        if (group.isEmpty() || group.length() > 4) {
            return -1;
        }
        int val = 0;
        for (int i = 0; i < group.length(); i++) {
            int digit = Character.digit(group.charAt(i), 16);
            if (digit < 0) {
                return -1;
            }
            val = (val << 4) | digit;
        }
        return val;
    }

    private static String sanitizeIp(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        return trimmed.length() <= MAX_IP_LENGTH ? trimmed : trimmed.substring(0, MAX_IP_LENGTH);
    }
}
