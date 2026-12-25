package io.lume.framework.realtime;

import cn.dev33.satoken.dao.SaTokenDao;
import io.lume.framework.security.RedisSaTokenDao;
import io.lume.framework.security.SecurityProperties;
import io.lume.framework.web.JacksonConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Verifies Spring Boot 4 conditional wiring for both single-node (memory/local)
 * and multi-node cluster (redis/redis) configurations.
 */
class FrameworkWiringTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(
            TestInfraConfiguration.class,
            JacksonConfiguration.class,
            SecurityProperties.class,
            RedisSaTokenDao.class,
            RealtimeProperties.class,
            SseLocalRegistry.class,
            LocalSseMessageBroker.class,
            RedisSseMessageBroker.class,
            SseHub.class
        );

    @Test
    void wiresMemorySessionAndLocalSseBrokerByDefault() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(SseHub.class);
            assertThat(context).hasSingleBean(LocalSseMessageBroker.class);
            assertThat(context).doesNotHaveBean(RedisSseMessageBroker.class);
            assertThat(context).doesNotHaveBean(RedisMessageListenerContainer.class);
            assertThat(context).doesNotHaveBean(SaTokenDao.class);
        });
    }

    @Test
    void wiresRedisSaTokenDaoAndRedisSseBrokerWhenClusterModeEnabled() {
        contextRunner
            .withPropertyValues(
                "lume.security.session-store=redis",
                "lume.realtime.sse-broker=redis",
                "lume.realtime.redis-channel=lume:sse:test"
            )
            .run(context -> {
                assertThat(context).hasSingleBean(SseHub.class);
                assertThat(context).hasSingleBean(RedisSaTokenDao.class);
                assertThat(context).hasSingleBean(SaTokenDao.class);
                assertThat(context).hasSingleBean(RedisSseMessageBroker.class);
                assertThat(context).hasSingleBean(RedisMessageListenerContainer.class);
                assertThat(context).doesNotHaveBean(LocalSseMessageBroker.class);
                assertThat(context.getBean(RealtimeProperties.class).getRedisChannel()).isEqualTo("lume:sse:test");
            });
    }

    @Configuration
    @EnableConfigurationProperties
    static class TestInfraConfiguration {

        @Bean
        RedisConnectionFactory redisConnectionFactory() {
            return mock(RedisConnectionFactory.class);
        }

        @Bean
        StringRedisTemplate stringRedisTemplate() {
            return mock(StringRedisTemplate.class);
        }

        @Bean
        JsonMapper jsonMapper(JacksonConfiguration jacksonConfiguration) {
            return JsonMapper.builder()
                .addModule(jacksonConfiguration.lumeJacksonModule())
                .build();
        }

        /**
         * Avoids opening a real Redis Pub/Sub socket during offline unit tests while
         * still verifying that {@link RedisMessageListenerContainer} is wired cleanly.
         */
        @Bean
        static BeanPostProcessor disableRedisContainerAutoStartupForTest() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessBeforeInitialization(Object bean, String beanName) {
                    if (bean instanceof RedisMessageListenerContainer container) {
                        container.setAutoStartup(false);
                    }
                    return bean;
                }
            };
        }
    }
}
