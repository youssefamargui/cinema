package fr.cineresa.films.repository;

import fr.cineresa.films.domain.Projection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectionRepository extends JpaRepository<Projection, Long> {
    List<Projection> findAllByFilm_Id(Long filmId);

    boolean existsByFilm_Id(Long filmId);
}
