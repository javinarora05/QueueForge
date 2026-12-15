package com.queueforge.api.idempotency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.job.CreateJobRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RequestHashServiceTest {
    private final RequestHashService service = new RequestHashService(new ObjectMapper());

    @Test
    void objectFieldOrderDoesNotChangeRequestHash() throws Exception {
        CreateJobRequest first = new CreateJobRequest("SEND_EMAIL", new ObjectMapper().readTree("{\"to\":\"a\",\"subject\":\"b\"}"), null, null, null);
        CreateJobRequest second = new CreateJobRequest("SEND_EMAIL", new ObjectMapper().readTree("{\"subject\":\"b\",\"to\":\"a\"}"), null, null, null);

        assertThat(service.hash(first, 5)).isEqualTo(service.hash(second, 5));
    }

    @Test
    void differentPayloadProducesDifferentHash() throws Exception {
        CreateJobRequest first = new CreateJobRequest("SEND_EMAIL", new ObjectMapper().readTree("{\"to\":\"a\"}"), null, null, null);
        CreateJobRequest second = new CreateJobRequest("SEND_EMAIL", new ObjectMapper().readTree("{\"to\":\"b\"}"), null, null, null);

        assertThat(service.hash(first, 5)).isNotEqualTo(service.hash(second, 5));
    }
}
