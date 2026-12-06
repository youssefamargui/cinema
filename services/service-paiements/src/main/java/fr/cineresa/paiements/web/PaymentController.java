package fr.cineresa.paiements.web;

import fr.cineresa.paiements.api.PaymentDtos;
import fr.cineresa.paiements.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/payments")
public class PaymentController {
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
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

}
