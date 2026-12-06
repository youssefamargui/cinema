package fr.cineresa.films.service;

import fr.cineresa.films.api.ProjectionDtos;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.films.domain.Movie;
import fr.cineresa.films.domain.Projection;
import fr.cineresa.films.domain.SeatAllocationStatus;
import fr.cineresa.films.repository.MovieRepository;
import fr.cineresa.films.repository.ProjectionRepository;
import fr.cineresa.films.messaging.SagaOutbox;
import fr.cineresa.films.repository.SeatAllocationRepository;
import fr.cineresa.films.web.ConflictException;
import fr.cineresa.films.web.NotFoundException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ProjectionService {
    private final ProjectionRepository projectionRepository;
    private final MovieRepository movieRepository;
    private final SeatAllocationRepository allocationRepository;
    private final SagaOutbox sagaOutbox;

    public ProjectionService(ProjectionRepository projectionRepository, MovieRepository movieRepository,
                             SeatAllocationRepository allocationRepository, SagaOutbox sagaOutbox) {
        this.projectionRepository = projectionRepository;
        this.movieRepository = movieRepository;
        this.allocationRepository = allocationRepository;
        this.sagaOutbox = sagaOutbox;
    }

    public ProjectionDtos.Response create(ProjectionDtos.Request request) {
        Movie movie = requireMovie(request.filmId());
        return toResponse(projectionRepository.save(new Projection(movie, request.nomSalle(),
                request.dateHeure(), request.tarifUnitaire(), request.placesTotales())));
    }

    @Transactional(readOnly = true)
    public List<ProjectionDtos.Response> findAll(Long filmId) {
        List<Projection> projections = filmId == null
                ? projectionRepository.findAll(Sort.by("dateHeure"))
                : projectionRepository.findAllByFilm_Id(filmId);
        return projections.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ProjectionDtos.Response findById(Long id) {
        return toResponse(requireProjection(id));
    }

    public ProjectionDtos.Response update(Long id, ProjectionDtos.Request request) {
        Projection projection = requireProjection(id);
        Movie movie = requireMovie(request.filmId());
        projection.update(movie, request.nomSalle(), request.dateHeure(),
                request.tarifUnitaire(), request.placesTotales());
        return toResponse(projection);
    }

    public void delete(Long id) {
        if (allocationRepository.existsByProjection_IdAndStatus(id, SeatAllocationStatus.RESERVED)) {
            throw new ConflictException("PROJECTION_HAS_RESERVED_SEATS",
                    "La séance ne peut pas être supprimée tant que des places sont réservées");
        }
        projectionRepository.delete(requireProjection(id));
    }

    public ProjectionDtos.Response cancel(Long id) {
        Projection projection = requireProjection(id);
        if (projection.getStatut() != fr.cineresa.films.domain.ProjectionStatus.ANNULEE) {
            projection.cancel();
            projectionRepository.save(projection);
            sagaOutbox.enqueue(SagaEventFactory.create(SagaEventType.SCREENING_CANCELLED, null, id,
                    null, null, null, null, null, null, "SCREENING_CANCELLED"));
        }
        return toResponse(projection);
    }

    private Projection requireProjection(Long id) {
        return projectionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("PROJECTION_NOT_FOUND", "Séance introuvable : " + id));
    }

    private Movie requireMovie(Long id) {
        return movieRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("MOVIE_NOT_FOUND", "Film introuvable : " + id));
    }

    private ProjectionDtos.Response toResponse(Projection projection) {
        return new ProjectionDtos.Response(projection.getId(), projection.getFilm().getId(),
                projection.getNomSalle(), projection.getDateHeure(), projection.getTarifUnitaire(),
                projection.getPlacesTotales(), projection.getPlacesRestantes(), projection.getStatut());
    }
}
