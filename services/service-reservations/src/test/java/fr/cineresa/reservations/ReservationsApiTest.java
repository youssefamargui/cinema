package fr.cineresa.reservations;

import fr.cineresa.reservations.api.ReservationDtos;
import fr.cineresa.reservations.client.InventoryClient;
import fr.cineresa.reservations.client.PaymentClient;
import fr.cineresa.reservations.client.ProjectionClient;
import fr.cineresa.reservations.client.UserClient;
import fr.cineresa.reservations.messaging.NotificationPublisher;
import feign.FeignException;
import feign.Request;
import feign.Response;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReservationsApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserClient userClient;

    @MockBean
    private ProjectionClient projectionClient;

    @MockBean
    private InventoryClient inventoryClient;

    @MockBean
    private PaymentClient paymentClient;

    @MockBean
    private NotificationPublisher notificationPublisher;

    @Test
    void confirmsReservationOnlyAfterPaymentAndReturnsEnrichedDetails() throws Exception {
        when(userClient.getUser(7L))
                .thenReturn(new ReservationDtos.UserInfo(7L, "Amal Benali", "amal@example.com", "SPECTATEUR", true));
        when(projectionClient.getProjection(12L)).thenReturn(projection(12L));
        when(inventoryClient.reserve(eq(12L), any())).thenAnswer(invocation -> {
            ReservationDtos.InventoryReserveRequest request = invocation.getArgument(1);
            return new ReservationDtos.InventoryResponse(request.operationId(), 12L,
                    request.nombrePlaces(), "RESERVED", 8);
        });
        when(paymentClient.create(any(), any())).thenAnswer(invocation -> {
            ReservationDtos.PaymentCreateRequest request = invocation.getArgument(1);
            return new ReservationDtos.PaymentResponse(31L, request.reservationId(),
                    request.montant(), request.moyen(), "ENCAISSE");
        });
        when(projectionClient.getMovie(3L))
                .thenReturn(new ReservationDtos.MovieInfo(3L, "Le Voyage", 112, "Aventure", 10));
        when(paymentClient.findByReservationId(any()))
                .thenAnswer(invocation -> new ReservationDtos.PaymentResponse(31L,
                        invocation.getArgument(0), new BigDecimal("24.00"), "CARTE", "ENCAISSE"));

        String response = mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "reservation-success-7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"projectionId":12,"nombrePlaces":2}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.montant").value(24.0))
                .andExpect(jsonPath("$.paymentId").value(31))
                .andExpect(jsonPath("$.codeQR").value(org.hamcrest.Matchers.matchesPattern("CR-[0-9]+-[0-9a-f]{8}")))
                .andReturn().getResponse().getContentAsString();

        JsonNode reservation = objectMapper.readTree(response);
        long reservationId = reservation.get("id").asLong();
        verify(notificationPublisher).reservationConfirmed(any());
        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "reservation-success-7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"projectionId":12,"nombrePlaces":2}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(reservationId))
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "reservation-success-7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"projectionId":12,"nombrePlaces":1}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        verify(inventoryClient, times(1)).reserve(eq(12L), any());
        verify(paymentClient, times(1)).create(any(), any());

        mockMvc.perform(get("/reservations/{id}/details", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.email").value("amal@example.com"))
                .andExpect(jsonPath("$.projection.film.titre").value("Le Voyage"))
                .andExpect(jsonPath("$.paiement.statut").value("ENCAISSE"));
    }

    @Test
    void rejectsInactiveUserBeforeReservingAnySeats() throws Exception {
        when(userClient.getUser(8L))
                .thenReturn(new ReservationDtos.UserInfo(8L, "Inactif", "off@example.com", "SPECTATEUR", false));

        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "inactive-user-8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":8,"projectionId":12,"nombrePlaces":1}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_INACTIVE"));

        verify(inventoryClient, never()).reserve(any(), any());
    }

    @Test
    void requiresIdempotencyKeyForReservationCreation() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"projectionId":12,"nombrePlaces":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void confirmsFreeProjectionWithoutCreatingZeroValuePayment() throws Exception {
        when(userClient.getUser(11L))
                .thenReturn(new ReservationDtos.UserInfo(11L, "Amal", "amal4@example.com", "SPECTATEUR", true));
        when(projectionClient.getProjection(16L)).thenReturn(projection(16L, BigDecimal.ZERO));
        when(inventoryClient.reserve(eq(16L), any())).thenAnswer(invocation -> {
            ReservationDtos.InventoryReserveRequest request = invocation.getArgument(1);
            return new ReservationDtos.InventoryResponse(request.operationId(), 16L,
                    request.nombrePlaces(), "RESERVED", 9);
        });

        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "free-projection-11")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":11,"projectionId":16,"nombrePlaces":1}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.montant").value(0))
                .andExpect(jsonPath("$.paymentId").doesNotExist());

        verify(paymentClient, never()).create(any(), any());
    }

    @Test
    void keepsReservationPendingWhenPaymentOutcomeCannotBeRecovered() throws Exception {
        when(userClient.getUser(17L))
                .thenReturn(new ReservationDtos.UserInfo(17L, "Amal", "amal5@example.com", "SPECTATEUR", true));
        when(projectionClient.getProjection(17L)).thenReturn(projection(17L));
        when(inventoryClient.reserve(eq(17L), any())).thenAnswer(invocation -> {
            ReservationDtos.InventoryReserveRequest request = invocation.getArgument(1);
            return new ReservationDtos.InventoryResponse(request.operationId(), 17L,
                    request.nombrePlaces(), "RESERVED", 8);
        });
        when(paymentClient.create(any(), any())).thenThrow(feignError(500, "/payments"));
        when(paymentClient.findByReservationId(any())).thenThrow(feignError(503, "/payments"));

        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "uncertain-payment-17")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":17,"projectionId":17,"nombrePlaces":2}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

        mockMvc.perform(get("/reservations").param("userId", "17"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].statut").value("EN_ATTENTE_PAIEMENT"));
        verify(inventoryClient, never()).release(eq(17L), any());
    }

    @Test
    void unknownUserIsRejectedBeforeSeatReservation() throws Exception {
        when(userClient.getUser(88L)).thenThrow(feignError(404, "/users/88"));

        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "unknown-user-88")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":88,"projectionId":12,"nombrePlaces":1}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));

        verify(inventoryClient, never()).reserve(any(), any());
    }

    @Test
    void insufficientSeatsDoNotCreateOrChargeReservation() throws Exception {
        when(userClient.getUser(10L))
                .thenReturn(new ReservationDtos.UserInfo(10L, "Amal", "amal3@example.com", "SPECTATEUR", true));
        when(projectionClient.getProjection(15L)).thenReturn(projection(15L));
        when(inventoryClient.reserve(eq(15L), any())).thenThrow(feignError(409, "/projections/15/seats/reserve"));

        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "insufficient-seats-10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":10,"projectionId":15,"nombrePlaces":2}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEATS_UNAVAILABLE"));

        verify(paymentClient, never()).create(any(), any());
        mockMvc.perform(get("/reservations").param("userId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].statut").value("ANNULEE"));
    }

    @Test
    void declinedPaymentReleasesSeatsAndLeavesReservationCancelled() throws Exception {
        when(userClient.getUser(9L))
                .thenReturn(new ReservationDtos.UserInfo(9L, "Amal", "amal2@example.com", "SPECTATEUR", true));
        when(projectionClient.getProjection(14L)).thenReturn(projection(14L));
        when(inventoryClient.reserve(eq(14L), any())).thenAnswer(invocation -> {
            ReservationDtos.InventoryReserveRequest request = invocation.getArgument(1);
            return new ReservationDtos.InventoryResponse(request.operationId(), 14L,
                    request.nombrePlaces(), "RESERVED", 4);
        });
        when(paymentClient.create(any(), any())).thenAnswer(invocation -> {
            ReservationDtos.PaymentCreateRequest request = invocation.getArgument(1);
            return new ReservationDtos.PaymentResponse(44L, request.reservationId(),
                    request.montant(), request.moyen(), "ECHOUE");
        });
        when(inventoryClient.release(eq(14L), any())).thenAnswer(invocation -> {
            ReservationDtos.InventoryReleaseRequest request = invocation.getArgument(1);
            return new ReservationDtos.InventoryResponse(request.operationId(), 14L, 1, "RELEASED", 5);
        });
        when(paymentClient.findByReservationId(any())).thenAnswer(invocation -> {
            Long reservationId = invocation.getArgument(0);
            return new ReservationDtos.PaymentResponse(44L, reservationId,
                    new BigDecimal("12.00"), "CARTE", "ECHOUE");
        });

        mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "declined-payment-9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":9,"projectionId":14,"nombrePlaces":1}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_DECLINED"));

        verify(notificationPublisher).reservationCancelled(any());
        mockMvc.perform(get("/reservations").param("userId", "9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].statut").value("ANNULEE"))
                .andExpect(jsonPath("$[0].codeQR").doesNotExist());
        verify(inventoryClient).release(eq(14L), any());
    }

    @Test
    void cancellationRefundsPaymentAndPublishesBothEvents() throws Exception {
        when(userClient.getUser(18L))
                .thenReturn(new ReservationDtos.UserInfo(18L, "Amal", "amal6@example.com", "SPECTATEUR", true));
        when(projectionClient.getProjection(18L)).thenReturn(projection(18L));
        when(inventoryClient.reserve(eq(18L), any())).thenAnswer(invocation -> {
            ReservationDtos.InventoryReserveRequest request = invocation.getArgument(1);
            return new ReservationDtos.InventoryResponse(request.operationId(), 18L,
                    request.nombrePlaces(), "RESERVED", 8);
        });
        when(inventoryClient.release(eq(18L), any())).thenAnswer(invocation -> {
            ReservationDtos.InventoryReleaseRequest request = invocation.getArgument(1);
            return new ReservationDtos.InventoryResponse(request.operationId(), 18L, 2, "RELEASED", 10);
        });
        when(paymentClient.create(any(), any())).thenAnswer(invocation -> {
            ReservationDtos.PaymentCreateRequest request = invocation.getArgument(1);
            return new ReservationDtos.PaymentResponse(68L, request.reservationId(),
                    request.montant(), request.moyen(), "ENCAISSE");
        });
        when(paymentClient.findByReservationId(any())).thenAnswer(invocation ->
                new ReservationDtos.PaymentResponse(68L, invocation.getArgument(0),
                        new BigDecimal("24.00"), "CARTE", "ENCAISSE"));
        when(paymentClient.refund(68L)).thenAnswer(invocation ->
                new ReservationDtos.PaymentResponse(68L, 1L,
                        new BigDecimal("24.00"), "CARTE", "REMBOURSE"));

        String response = mockMvc.perform(post("/reservations")
                        .header("Idempotency-Key", "refund-flow-18")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":18,"projectionId":18,"nombrePlaces":2}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long reservationId = objectMapper.readTree(response).get("id").asLong();

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REMBOURSEE"));

        verify(notificationPublisher).reservationCancelled(any());
        verify(notificationPublisher).paymentRefunded(any());
        verify(inventoryClient).release(eq(18L), any());
    }

    private ProjectionClient.ProjectionResponse projection(Long id) {
        return projection(id, new BigDecimal("12.00"));
    }

    private ProjectionClient.ProjectionResponse projection(Long id, BigDecimal unitPrice) {
        return new ProjectionClient.ProjectionResponse(id, 3L, "Salle 1",
                LocalDateTime.now().plusDays(2).withNano(0), unitPrice,
                10, 10, "PROGRAMMEE");
    }

    private FeignException feignError(int status, String path) {
        Request request = Request.create(Request.HttpMethod.GET, path, Map.of(),
                null, StandardCharsets.UTF_8, null);
        Response response = Response.builder().status(status).reason("remote error")
                .request(request).headers(Map.of()).body(new byte[0]).build();
        return FeignException.errorStatus(path, response);
    }
}
