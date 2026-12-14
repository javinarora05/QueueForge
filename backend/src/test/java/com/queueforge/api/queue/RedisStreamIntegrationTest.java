package com.queueforge.api.queue;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class RedisStreamIntegrationTest {
    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate template;
    private static final String STREAM = "queueforge:test:jobs";
    private static final String GROUP = "queueforge-test-workers";

    @BeforeAll
    static void setUp() {
        RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(
                REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory = new LettuceConnectionFactory(configuration);
        connectionFactory.afterPropertiesSet();
        template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        template.opsForStream().add(STREAM, Map.of("eventType", "TEST", "jobId", "job-1"));
        template.opsForStream().createGroup(STREAM, ReadOffset.from("0-0"), GROUP);
    }

    @AfterAll
    static void tearDown() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @Test
    void consumerGroupDeliversAndAcknowledgesMessage() {
        List<MapRecord<String, String, String>> records = template.opsForStream().read(
                Consumer.from(GROUP, "consumer-1"),
                StreamReadOptions.empty().count(1).block(Duration.ofSeconds(1)),
                StreamOffset.create(STREAM, ReadOffset.lastConsumed()));

        assertThat(records).hasSize(1);
        assertThat(records.getFirst().getValue().get("jobId")).isEqualTo("job-1");
        assertThat(template.opsForStream().acknowledge(STREAM, GROUP, records.getFirst().getId())).isEqualTo(1L);
        assertThat(template.opsForStream().pending(STREAM, GROUP).getTotalPendingMessages()).isZero();
    }
}
