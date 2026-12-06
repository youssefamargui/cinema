package fr.cineresa.notifications.messaging;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record NotificationEvent(
        UUID eventId,
        String eventType,
        Long reservationId,
        String recipient,
        int nombrePlaces,
        BigDecimal montant,
        String codeQR,
        LocalDateTime occurredAt
) {
}
