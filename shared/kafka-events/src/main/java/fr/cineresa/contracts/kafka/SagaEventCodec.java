package fr.cineresa.contracts.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

public class SagaEventCodec {
    private final ObjectMapper objectMapper;

    public SagaEventCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String write(SagaEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize saga event " + event.eventId(), ex);
        }
    }

    public SagaEvent read(String payload) {
        try {
            SagaEvent event = objectMapper.readValue(payload, SagaEvent.class);
            if (event.eventId() == null || event.type() == null || event.occurredAt() == null) {
                throw new IllegalArgumentException("Saga event requires eventId, type, and occurredAt");
            }
            return event;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Saga event payload is invalid", ex);
        }
    }
}
