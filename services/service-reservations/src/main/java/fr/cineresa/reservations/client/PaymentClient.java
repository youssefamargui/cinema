package fr.cineresa.reservations.client;

import fr.cineresa.reservations.api.ReservationDtos;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "service-paiements")
public interface PaymentClient {
    @PostMapping("/payments")
    ReservationDtos.PaymentResponse create(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @RequestBody ReservationDtos.PaymentCreateRequest request);

    @GetMapping(value = "/payments", params = "reservationId")
    ReservationDtos.PaymentResponse findByReservationId(@RequestParam("reservationId") Long reservationId);

    @PostMapping("/payments/{id}/refund")
    ReservationDtos.PaymentResponse refund(@PathVariable("id") Long id);
}
