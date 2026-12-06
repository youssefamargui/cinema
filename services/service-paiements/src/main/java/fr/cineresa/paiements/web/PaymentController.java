package fr.cineresa.paiements.web;

import fr.cineresa.paiements.api.PaymentDtos;
import fr.cineresa.paiements.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@RestController
@RequestMapping("/payments")
@Validated
public class PaymentController {
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentDtos.Response create(@Valid @RequestBody PaymentDtos.CreateRequest request,
                                       @RequestHeader("Idempotency-Key")
                                       @NotBlank @Size(max = 128) String idempotencyKey) {
        return paymentService.create(request, idempotencyKey);
    }

    @GetMapping(params = "reservationId")
    public PaymentDtos.Response findByReservationId(@RequestParam("reservationId") Long reservationId) {
        return paymentService.findByReservationId(reservationId);
    }

    @GetMapping
    public List<PaymentDtos.Response> findAll() {
        return paymentService.findAll();
    }

    @GetMapping("/{id}")
    public PaymentDtos.Response findById(@PathVariable("id") Long id) {
        return paymentService.findById(id);
    }

    @PostMapping("/{id}/refund")
    public PaymentDtos.Response refund(@PathVariable("id") Long id) {
        return paymentService.refund(id);
    }
}
