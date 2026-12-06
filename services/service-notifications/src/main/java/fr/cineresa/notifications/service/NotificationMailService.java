package fr.cineresa.notifications.service;

import fr.cineresa.contracts.kafka.SagaEvent;
import fr.cineresa.contracts.kafka.SagaEventType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class NotificationMailService {
    private final JavaMailSender mailSender;
    private final String senderAddress;

    public NotificationMailService(JavaMailSender mailSender,
                                   @Value("${cineresa.notifications.mail-from:no-reply@cineresa.local}")
                                   String senderAddress) {
        this.mailSender = mailSender;
        this.senderAddress = senderAddress;
    }

    public void send(SagaEvent event) {
        if (event.recipient() == null || event.recipient().isBlank()) {
            throw new IllegalArgumentException("Notification event requires a recipient");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(event.recipient());
        message.setSubject(subject(event.type()));
        message.setText(body(event));
        mailSender.send(message);
    }

    private String subject(String type) {
        return switch (type) {
            case SagaEventType.RESERVATION_CONFIRMED -> "Réservation confirmée";
            case SagaEventType.RESERVATION_CANCELLED -> "Réservation annulée";
            case SagaEventType.PAYMENT_REFUNDED -> "Remboursement effectué";
            default -> throw new IllegalArgumentException("Unsupported notification event: " + type);
        };
    }

    private String body(SagaEvent event) {
        return switch (event.type()) {
            case SagaEventType.RESERVATION_CONFIRMED -> "Votre réservation #" + event.reservationId()
                    + " est confirmée.\nNombre de places : " + event.nombrePlaces()
                    + "\nMontant : " + event.montant() + " EUR\nCode QR : " + event.codeQR();
            case SagaEventType.RESERVATION_CANCELLED -> "Votre réservation #" + event.reservationId()
                    + " a été annulée.\nMotif : " + event.motif();
            case SagaEventType.PAYMENT_REFUNDED -> "Le remboursement de la réservation #"
                    + event.reservationId() + " a été effectué.\nMontant : " + event.montant() + " EUR";
            default -> throw new IllegalArgumentException("Unsupported notification event: " + event.type());
        };
    }
}
