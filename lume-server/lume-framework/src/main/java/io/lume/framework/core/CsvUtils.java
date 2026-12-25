package io.lume.framework.core;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight RFC 4180 CSV encoder/decoder with UTF-8 BOM for zero-dependency Excel compatibility.
 */
public final class CsvUtils {

    private static final byte[] UTF8_BOM = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    public static final long DEFAULT_MAX_BYTES = 10L * 1024 * 1024;
    public static final int DEFAULT_MAX_ROWS = 10_000;

    private CsvUtils() {
    }

    public static byte[] writeCsv(List<String> headers, List<List<String>> rows) {
        StringBuilder sb = new StringBuilder();
        appendRow(sb, headers);
        for (List<String> row : rows) {
            appendRow(sb, row);
        }
        byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[UTF8_BOM.length + content.length];
        System.arraycopy(UTF8_BOM, 0, result, 0, UTF8_BOM.length);
        System.arraycopy(content, 0, result, UTF8_BOM.length, content.length);
        return result;
    }

    public static List<List<String>> readCsv(InputStream inputStream) throws IOException {
        return readCsv(inputStream, DEFAULT_MAX_ROWS, DEFAULT_MAX_BYTES);
    }

    public static List<List<String>> readCsv(InputStream inputStream, int maxRows, long maxBytes) throws IOException {
        BoundedInputStream bounded = new BoundedInputStream(new BufferedInputStream(inputStream), maxBytes);
        PushbackInputStream pushback = new PushbackInputStream(bounded, 3);
        byte[] bom = new byte[3];
        int n = pushback.read(bom, 0, 3);
        if (n == 3 && bom[0] == UTF8_BOM[0] && bom[1] == UTF8_BOM[1] && bom[2] == UTF8_BOM[2]) {
            // Consumed UTF-8 BOM
        } else if (n > 0) {
            pushback.unread(bom, 0, n);
        }

        List<List<String>> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        boolean pendingQuote = false;
        boolean pendingCr = false;

        try (InputStreamReader reader = new InputStreamReader(pushback, StandardCharsets.UTF_8)) {
            char[] buf = new char[4096];
            int read;
            while ((read = reader.read(buf)) != -1) {
                for (int i = 0; i < read; i++) {
                    char ch = buf[i];
                    if (pendingCr) {
                        pendingCr = false;
                        if (ch == '\n') {
                            continue;
                        }
                    }
                    if (pendingQuote) {
                        pendingQuote = false;
                        if (ch == '"') {
                            cell.append('"');
                            continue;
                        }
                        inQuotes = false;
                    }
                    if (inQuotes) {
                        if (ch == '"') {
                            pendingQuote = true;
                        } else {
                            cell.append(ch);
                        }
                    } else if (ch == '"') {
                        inQuotes = true;
                    } else if (ch == ',') {
                        currentRow.add(cell.toString().trim());
                        cell.setLength(0);
                    } else if (ch == '\r' || ch == '\n') {
                        if (ch == '\r') {
                            pendingCr = true;
                        }
                        currentRow.add(cell.toString().trim());
                        cell.setLength(0);
                        if (currentRow.stream().anyMatch(s -> !s.isEmpty())) {
                            if (maxRows > 0 && rows.size() >= maxRows) {
                                throw new BizException(CommonErrorCode.BAD_REQUEST, "CSV 行数超过上限（最多 " + maxRows + " 行）");
                            }
                            rows.add(currentRow);
                        }
                        currentRow = new ArrayList<>();
                    } else {
                        cell.append(ch);
                    }
                }
            }
        }
        if (cell.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(cell.toString().trim());
            if (currentRow.stream().anyMatch(s -> !s.isEmpty())) {
                if (maxRows > 0 && rows.size() >= maxRows) {
                    throw new BizException(CommonErrorCode.BAD_REQUEST, "CSV 行数超过上限（最多 " + maxRows + " 行）");
                }
                rows.add(currentRow);
            }
        }
        return rows;
    }

    private static final class BoundedInputStream extends InputStream {
        private final InputStream delegate;
        private final long maxBytes;
        private long count;

        BoundedInputStream(InputStream delegate, long maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            int b = delegate.read();
            if (b != -1) {
                advance(1);
            }
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = delegate.read(b, off, len);
            if (n > 0) {
                advance(n);
            }
            return n;
        }

        private void advance(int delta) {
            count += delta;
            if (maxBytes > 0 && count > maxBytes) {
                throw new BizException(CommonErrorCode.PAYLOAD_TOO_LARGE, "CSV 文件体积超过上限");
            }
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }

    private static void appendRow(StringBuilder sb, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCell(values.get(i)));
        }
        sb.append("\r\n");
    }

    private static String escapeCell(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw;
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        boolean needsQuote = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r");
        if (!needsQuote) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
