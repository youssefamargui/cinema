package fr.cineresa.reservations.web;

import fr.cineresa.reservations.api.ReservationDtos;
import fr.cineresa.reservations.service.ReservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@RestController
@RequestMapping("/reservations")
@Validated
public class ReservationController {
    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationDtos.Response create(@Valid @RequestBody ReservationDtos.CreateRequest request,
                                           @RequestHeader("Idempotency-Key")
                                           @NotBlank @Size(max = 128) String idempotencyKey) {
        return reservationService.create(request, idempotencyKey);
    }

    @GetMapping
    public List<ReservationDtos.Response> findAll(
            @RequestParam(value = "userId", required = false) Long userId) {
        return reservationService.findAll(userId);
    }

    @GetMapping("/{id}")
    public ReservationDtos.Response findById(@PathVariable("id") Long id) {
        return reservationService.findById(id);
    }

    @GetMapping("/{id}/details")
    public ReservationDtos.DetailsResponse findDetails(@PathVariable("id") Long id) {
        return reservationService.findDetails(id);
    }

    @PostMapping("/{id}/cancel")
    public ReservationDtos.Response cancel(@PathVariable("id") Long id) {
        return reservationService.cancel(id);
    }

    @PutMapping("/{id}/status")
    public ReservationDtos.Response updateStatus(@PathVariable("id") Long id,
                                                 @Valid @RequestBody ReservationDtos.StatusRequest request) {
        return reservationService.updateStatus(id, request);
    }
}
