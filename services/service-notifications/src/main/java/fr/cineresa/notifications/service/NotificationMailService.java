package fr.cineresa.notifications.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.notifications.messaging.NotificationEvent;
import fr.cineresa.notifications.messaging.NotificationRabbitConfiguration;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;

@Service
public class NotificationMailService {
    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper;
    private final String senderAddress;

    public NotificationMailService(JavaMailSender mailSender, ObjectMapper objectMapper,
                                   @Value("${cineresa.notifications.mail-from:no-reply@cineresa.local}")
                                   String senderAddress) {
        this.mailSender = mailSender;
        this.objectMapper = objectMapper;
        this.senderAddress = senderAddress;
    }

    @RabbitListener(queues = NotificationRabbitConfiguration.CONFIRMED_QUEUE)
    public void reservationConfirmed(String payload) {
        NotificationEvent event = parse(payload, "RESERVATION_CONFIRMED");
        send(event, "Réservation confirmée",
                "Votre réservation #" + event.reservationId() + " est confirmée.\n"
                        + "Nombre de places : " + event.nombrePlaces() + "\n"
                        + "Montant : " + event.montant() + " EUR\n"
                        + "Code QR : " + event.codeQR());
    }

    @RabbitListener(queues = NotificationRabbitConfiguration.CANCELLED_QUEUE)
    public void reservationCancelled(String payload) {
        NotificationEvent event = parse(payload, "RESERVATION_CANCELLED");
        send(event, "Réservation annulée",
                "Votre réservation #" + event.reservationId() + " a été annulée.\n"
                        + "Nombre de places annulées : " + event.nombrePlaces() + "\n"
                        + "Montant concerné : " + event.montant() + " EUR");
    }

    @RabbitListener(queues = NotificationRabbitConfiguration.REFUNDED_QUEUE)
    public void paymentRefunded(String payload) {
        NotificationEvent event = parse(payload, "PAYMENT_REFUNDED");
        send(event, "Remboursement effectué",
                "Le remboursement de la réservation #" + event.reservationId()
                        + " a été effectué.\nMontant remboursé : " + event.montant() + " EUR");
    }

    private NotificationEvent parse(String payload, String expectedType) {
        try {
            NotificationEvent event = objectMapper.readValue(payload, NotificationEvent.class);
            if (!expectedType.equals(event.eventType()) || event.eventId() == null
                    || event.recipient() == null || event.recipient().isBlank()
                    || event.reservationId() == null || event.montant() == null
                    || event.occurredAt() == null) {
                throw new IllegalArgumentException("Invalid notification event: " + expectedType);
            }
            return event;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Notification event payload is invalid", ex);
        }
    }

    private void send(NotificationEvent event, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(event.recipient());
        message.setSubject(subject);
        message.setText(body + "\nÉmis le : "
                + event.occurredAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        mailSender.send(message);
    }
}
