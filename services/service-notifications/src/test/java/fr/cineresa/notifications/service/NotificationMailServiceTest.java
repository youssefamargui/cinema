package fr.cineresa.notifications.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.notifications.messaging.NotificationEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import org.mockito.ArgumentCaptor;

class NotificationMailServiceTest {
    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private NotificationMailService notificationMailService;

    @BeforeEach
    void setUp() {
        notificationMailService = new NotificationMailService(mailSender, objectMapper, "no-reply@test.local");
    }

    @Test
    void sendsConfirmationEmailWithReservationDetails() throws Exception {
        notificationMailService.reservationConfirmed(event("RESERVATION_CONFIRMED", "CR-42-abcd1234"));

        SimpleMailMessage message = captureMessage();
        assertEquals("no-reply@test.local", message.getFrom());
        assertEquals("client@example.com", message.getTo()[0]);
        assertEquals("Réservation confirmée", message.getSubject());
        assertTrue(message.getText().contains("CR-42-abcd1234"));
    }

    @Test
    void sendsCancellationAndRefundEmails() throws Exception {
        notificationMailService.reservationCancelled(event("RESERVATION_CANCELLED", null));
        notificationMailService.paymentRefunded(event("PAYMENT_REFUNDED", null));

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, org.mockito.Mockito.times(2)).send(captor.capture());
        assertEquals("Réservation annulée", captor.getAllValues().get(0).getSubject());
        assertEquals("Remboursement effectué", captor.getAllValues().get(1).getSubject());
    }

    @Test
    void rejectsMalformedEventInsteadOfAcknowledgingIt() {
        assertThrows(IllegalArgumentException.class,
                () -> notificationMailService.reservationConfirmed("{invalid"));
        org.mockito.Mockito.verifyNoInteractions(mailSender);
    }

    private String event(String type, String qrCode) throws Exception {
        return objectMapper.writeValueAsString(new NotificationEvent(UUID.randomUUID(), type, 42L,
                "client@example.com", 2, new BigDecimal("24.00"), qrCode, LocalDateTime.now()));
    }

    private SimpleMailMessage captureMessage() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }
}
