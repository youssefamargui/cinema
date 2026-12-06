package fr.cineresa.films.web;

import fr.cineresa.films.api.SeatOperationDtos;
import fr.cineresa.films.service.ProjectionInventoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/projections/{projectionId}/seats")
public class ProjectionInventoryController {
    private final ProjectionInventoryService inventoryService;

    public ProjectionInventoryController(ProjectionInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/reserve")
    public SeatOperationDtos.Response reserve(@PathVariable("projectionId") Long projectionId,
                                              @Valid @RequestBody SeatOperationDtos.ReserveRequest request) {
        return inventoryService.reserve(projectionId, request);
    }

    @PostMapping("/release")
    @ResponseStatus(HttpStatus.OK)
    public SeatOperationDtos.Response release(@PathVariable("projectionId") Long projectionId,
                                              @Valid @RequestBody SeatOperationDtos.ReleaseRequest request) {
        return inventoryService.release(projectionId, request);
    }
}
