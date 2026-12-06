package fr.cineresa.films.web;

import fr.cineresa.films.api.ProjectionDtos;
import fr.cineresa.films.service.ProjectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/projections")
public class ProjectionController {
    private final ProjectionService projectionService;

    public ProjectionController(ProjectionService projectionService) {
        this.projectionService = projectionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectionDtos.Response create(@Valid @RequestBody ProjectionDtos.Request request) {
        return projectionService.create(request);
    }

    @GetMapping
    public List<ProjectionDtos.Response> findAll(@RequestParam(value = "filmId", required = false) Long filmId) {
        return projectionService.findAll(filmId);
    }

    @GetMapping("/{id}")
    public ProjectionDtos.Response findById(@PathVariable("id") Long id) {
        return projectionService.findById(id);
    }

    @PutMapping("/{id}")
    public ProjectionDtos.Response update(@PathVariable("id") Long id,
                                          @Valid @RequestBody ProjectionDtos.Request request) {
        return projectionService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        projectionService.delete(id);
    }

    @PostMapping("/{id}/cancel")
    public ProjectionDtos.Response cancel(@PathVariable("id") Long id) {
        return projectionService.cancel(id);
    }
}
