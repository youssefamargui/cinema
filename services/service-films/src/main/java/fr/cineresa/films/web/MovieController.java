package fr.cineresa.films.web;

import fr.cineresa.films.api.MovieDtos;
import fr.cineresa.films.service.MovieService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/movies")
public class MovieController {
    private final MovieService movieService;

    public MovieController(MovieService movieService) {
        this.movieService = movieService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MovieDtos.Response create(@Valid @RequestBody MovieDtos.Request request) {
        return movieService.create(request);
    }

    @GetMapping
    public List<MovieDtos.Response> findAll() {
        return movieService.findAll();
    }

    @GetMapping("/{id}")
    public MovieDtos.Response findById(@PathVariable("id") Long id) {
        return movieService.findById(id);
    }

    @PutMapping("/{id}")
    public MovieDtos.Response update(@PathVariable("id") Long id, @Valid @RequestBody MovieDtos.Request request) {
        return movieService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        movieService.delete(id);
    }
}
