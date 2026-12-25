package io.lume.framework.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.jdk.NumberSerializer;

import java.math.BigInteger;

/**
 * Jackson 3 JSON serialization defaults for JavaScript-safe 64-bit IDs.
 */
@Configuration
public class JacksonConfiguration {

    @Bean
    public SimpleModule lumeJacksonModule() {
        SimpleModule module = new SimpleModule("lume-core");
        module.addSerializer(Long.class, JsSafeLongSerializer.INSTANCE);
        module.addSerializer(Long.TYPE, JsSafeLongSerializer.INSTANCE);
        module.addSerializer(BigInteger.class, JsSafeLongSerializer.INSTANCE);
        return module;
    }

    /**
     * Serializes numbers beyond JavaScript's {@code Number.MAX_SAFE_INTEGER} as strings
     * while preserving normal numbers (e.g. pagination totals) as JSON numbers.
     */
    static final class JsSafeLongSerializer extends NumberSerializer {

        static final JsSafeLongSerializer INSTANCE = new JsSafeLongSerializer();
        private static final long MAX_SAFE_JS_INTEGER = 9_007_199_254_740_991L;
        private static final long MIN_SAFE_JS_INTEGER = -9_007_199_254_740_991L;
        private static final BigInteger MAX_SAFE_JS_BIGINT = BigInteger.valueOf(MAX_SAFE_JS_INTEGER);
        private static final BigInteger MIN_SAFE_JS_BIGINT = BigInteger.valueOf(MIN_SAFE_JS_INTEGER);

        private JsSafeLongSerializer() {
            super(Number.class);
        }

        @Override
        public void serialize(Number value, JsonGenerator gen, SerializationContext provider) {
            if (value instanceof BigInteger bi) {
                if (bi.compareTo(MIN_SAFE_JS_BIGINT) >= 0 && bi.compareTo(MAX_SAFE_JS_BIGINT) <= 0) {
                    super.serialize(value, gen, provider);
                } else {
                    gen.writeString(bi.toString());
                }
                return;
            }
            long numeric = value.longValue();
            if (numeric >= MIN_SAFE_JS_INTEGER && numeric <= MAX_SAFE_JS_INTEGER) {
                super.serialize(value, gen, provider);
            } else {
                gen.writeString(value.toString());
            }
        }
    }
}
