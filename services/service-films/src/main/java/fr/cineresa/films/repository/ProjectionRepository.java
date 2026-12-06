package fr.cineresa.films.repository;

import fr.cineresa.films.domain.Projection;
import fr.cineresa.films.domain.ProjectionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.LocalDateTime;

public interface ProjectionRepository extends JpaRepository<Projection, Long> {
    List<Projection> findAllByFilm_Id(Long filmId);

    boolean existsByFilm_Id(Long filmId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Projection p
            set p.placesRestantes = p.placesRestantes - :nombrePlaces
            where p.id = :projectionId
              and p.statut = :statut
              and p.dateHeure > :now
              and p.placesRestantes >= :nombrePlaces
            """)
    int reservePlaces(@Param("projectionId") Long projectionId,
                      @Param("nombrePlaces") int nombrePlaces,
                      @Param("statut") ProjectionStatus statut,
                      @Param("now") LocalDateTime now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Projection p
            set p.placesRestantes = p.placesRestantes + :nombrePlaces
            where p.id = :projectionId
              and p.placesRestantes <= p.placesTotales - :nombrePlaces
            """)
    int releasePlaces(@Param("projectionId") Long projectionId, @Param("nombrePlaces") int nombrePlaces);
}
