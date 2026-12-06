package fr.cineresa.contracts.kafka;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SagaEvent(
        UUID eventId,
        String type,
        Instant occurredAt,
        Long reservationId,
        Long projectionId,
        Long userId,
        String recipient,
        Integer nombrePlaces,
        BigDecimal montant,
        String moyen,
        String codeQR,
        String motif
) {
}
