package fr.cineresa.contracts.kafka;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class SagaEventFactory {
    private SagaEventFactory() {
    }

    public static SagaEvent create(String type, Long reservationId, Long projectionId, Long userId,
                                   String recipient, Integer nombrePlaces, BigDecimal montant,
                                   String moyen, String codeQR, String motif) {
        return new SagaEvent(UUID.randomUUID(), type, Instant.now(), reservationId, projectionId,
                userId, recipient, nombrePlaces, montant, moyen, codeQR, motif);
    }
}
