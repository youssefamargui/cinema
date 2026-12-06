package fr.cineresa.paiements;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.paiements.api.PaymentDtos;
import fr.cineresa.paiements.client.ReservationClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentsApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ReservationClient reservationClient;

    @Test
    void capturesOnceAndRefundsOnlyCapturedPayment() throws Exception {
        when(reservationClient.getReservation(50L))
                .thenReturn(new PaymentDtos.ReservationResponse(50L, new BigDecimal("24.00"), "EN_ATTENTE_PAIEMENT"));
        String request = """
                {"reservationId":50,"montant":24.00,"moyen":"CARTE"}
                """;
        String body = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "payment-50")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("ENCAISSE"))
                .andReturn().getResponse().getContentAsString();
        JsonNode payment = objectMapper.readTree(body);
        long paymentId = payment.get("id").asLong();

        mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "payment-50")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(payment.get("id").asLong()))
                .andExpect(jsonPath("$.statut").value("ENCAISSE"));

        mockMvc.perform(post("/payments/{id}/refund", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REMBOURSE"));

        mockMvc.perform(post("/payments/{id}/refund", paymentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_REFUNDABLE"));

        mockMvc.perform(get("/payments").param("reservationId", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REMBOURSE"));
    }

    @Test
    void rejectsAmountDifferentFromReservationTotal() throws Exception {
        when(reservationClient.getReservation(61L))
                .thenReturn(new PaymentDtos.ReservationResponse(61L, new BigDecimal("18.00"), "EN_ATTENTE_PAIEMENT"));

        mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "payment-61")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reservationId":61,"montant":20.00,"moyen":"CARTE"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_AMOUNT_MISMATCH"));
    }

    @Test
    void refusesToChargeAReservationAlreadyConfirmed() throws Exception {
        when(reservationClient.getReservation(72L))
                .thenReturn(new PaymentDtos.ReservationResponse(72L, new BigDecimal("12.00"), "CONFIRMEE"));

        mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "payment-72")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reservationId":72,"montant":12.00,"moyen":"CARTE"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_PAYABLE"));
    }

    @Test
    void rejectsReuseOfPaymentKeyWithDifferentRequest() throws Exception {
        when(reservationClient.getReservation(83L))
                .thenReturn(new PaymentDtos.ReservationResponse(83L, new BigDecimal("24.00"), "EN_ATTENTE_PAIEMENT"));

        mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "payment-83")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reservationId":83,"montant":24.00,"moyen":"CARTE"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "payment-83")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reservationId":83,"montant":25.00,"moyen":"CARTE"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void requiresIdempotencyKey() throws Exception {
        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reservationId":99,"montant":10.00,"moyen":"CARTE"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
