package fr.cineresa.films.service;

import fr.cineresa.films.api.MovieDtos;
import fr.cineresa.films.domain.Movie;
import fr.cineresa.films.repository.MovieRepository;
import fr.cineresa.films.repository.ProjectionRepository;
import fr.cineresa.films.web.NotFoundException;
import fr.cineresa.films.web.ConflictException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class MovieService {
    private final MovieRepository movieRepository;
    private final ProjectionRepository projectionRepository;

    public MovieService(MovieRepository movieRepository, ProjectionRepository projectionRepository) {
        this.movieRepository = movieRepository;
        this.projectionRepository = projectionRepository;
    }

    public MovieDtos.Response create(MovieDtos.Request request) {
        return toResponse(movieRepository.save(new Movie(
                request.titre(), request.dureeMinutes(), request.genre(), request.ageMinimum())));
    }

    @Transactional(readOnly = true)
    public List<MovieDtos.Response> findAll() {
        return movieRepository.findAll(Sort.by("id")).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public MovieDtos.Response findById(Long id) {
        return toResponse(requireMovie(id));
    }

    public MovieDtos.Response update(Long id, MovieDtos.Request request) {
        Movie movie = requireMovie(id);
        movie.update(request.titre(), request.dureeMinutes(), request.genre(), request.ageMinimum());
        return toResponse(movie);
    }

    public void delete(Long id) {
        Movie movie = requireMovie(id);
        if (projectionRepository.existsByFilm_Id(id)) {
            throw new ConflictException("MOVIE_HAS_PROJECTIONS",
                    "Le film ne peut pas être supprimé tant qu'il possède des séances");
        }
        movieRepository.delete(movie);
    }

    private Movie requireMovie(Long id) {
        return movieRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("MOVIE_NOT_FOUND", "Film introuvable : " + id));
    }

    private MovieDtos.Response toResponse(Movie movie) {
        return new MovieDtos.Response(movie.getId(), movie.getTitre(), movie.getDureeMinutes(),
                movie.getGenre(), movie.getAgeMinimum());
    }
}
