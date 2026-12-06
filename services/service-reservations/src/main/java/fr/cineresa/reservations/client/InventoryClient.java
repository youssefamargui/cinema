package fr.cineresa.reservations.client;

import fr.cineresa.reservations.api.ReservationDtos;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "service-films", contextId = "inventoryClient")
public interface InventoryClient {
    @PostMapping("/projections/{projectionId}/seats/reserve")
    ReservationDtos.InventoryResponse reserve(@PathVariable("projectionId") Long projectionId,
                                              @RequestBody ReservationDtos.InventoryReserveRequest request);

    @PostMapping("/projections/{projectionId}/seats/release")
    ReservationDtos.InventoryResponse release(@PathVariable("projectionId") Long projectionId,
                                              @RequestBody ReservationDtos.InventoryReleaseRequest request);
}
