package fr.cineresa.notifications;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.notifications.messaging.NotificationKafkaConsumer;
import fr.cineresa.notifications.messaging.ProcessedEventRepository;
import fr.cineresa.notifications.service.NotificationMailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.reset;

@SpringBootTest
class NotificationSagaTest {
    @Autowired
    private NotificationKafkaConsumer notificationKafkaConsumer;
    @Autowired
    private ProcessedEventRepository processedEventRepository;
    @Autowired
    private ObjectMapper objectMapper;
    @MockBean
    private NotificationMailService notificationMailService;

    @BeforeEach
    void resetState() {
        processedEventRepository.deleteAll();
        reset(notificationMailService);
    }

    @Test
    void duplicateNotificationEventSendsOneEmail() {
        var event = SagaEventFactory.create(SagaEventType.RESERVATION_CONFIRMED,
                17L, 23L, 5L, "amal@example.com", 2,
                new BigDecimal("24.00"), "CARTE", "qr-code", null);
        String payload = new SagaEventCodec(objectMapper).write(event);

        notificationKafkaConsumer.consume(payload);
        notificationKafkaConsumer.consume(payload);

        verify(notificationMailService, times(1)).send(event);
    }
}
