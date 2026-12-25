package io.lume.framework.core;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvUtilsTest {

    @Test
    void roundTripsUtf8CsvWithQuotesAndFormulaGuard() throws Exception {
        byte[] bytes = CsvUtils.writeCsv(
            List.of("name", "bio", "formula"),
            List.of(List.of("张三", "研发,\n\"架构\"", "=SUM(A1:A2)"))
        );

        // Starts with UTF-8 BOM for Excel compatibility
        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);

        List<List<String>> parsed = CsvUtils.readCsv(new ByteArrayInputStream(bytes));
        assertThat(parsed).hasSize(2);
        assertThat(parsed.get(0)).containsExactly("name", "bio", "formula");
        assertThat(parsed.get(1).get(0)).isEqualTo("张三");
        assertThat(parsed.get(1).get(1)).isEqualTo("研发,\n\"架构\"");
        assertThat(parsed.get(1).get(2)).isEqualTo("'=SUM(A1:A2)");
    }
}
