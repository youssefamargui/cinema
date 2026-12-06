package fr.cineresa.films.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "projections")
public class Projection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "film_id", nullable = false)
    private Movie film;

    @Column(nullable = false, length = 100)
    private String nomSalle;

    @Column(nullable = false)
    private LocalDateTime dateHeure;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal tarifUnitaire;

    @Column(nullable = false)
    private int placesTotales;

    @Column(nullable = false)
    private int placesRestantes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProjectionStatus statut;

    protected Projection() {
    }

    public Projection(Movie film, String nomSalle, LocalDateTime dateHeure,
                      BigDecimal tarifUnitaire, int placesTotales) {
        this.film = film;
        this.nomSalle = nomSalle;
        this.dateHeure = dateHeure;
        this.tarifUnitaire = tarifUnitaire;
        this.placesTotales = placesTotales;
        this.placesRestantes = placesTotales;
        this.statut = ProjectionStatus.PROGRAMMEE;
    }

    public void update(Movie film, String nomSalle, LocalDateTime dateHeure,
                       BigDecimal tarifUnitaire, int placesTotales) {
        int placesOccupees = this.placesTotales - this.placesRestantes;
        if (placesTotales < placesOccupees) {
            throw new IllegalArgumentException("Le nouveau stock est inférieur au nombre de places déjà réservées");
        }
        this.film = film;
        this.nomSalle = nomSalle;
        this.dateHeure = dateHeure;
        this.tarifUnitaire = tarifUnitaire;
        this.placesTotales = placesTotales;
        this.placesRestantes = placesTotales - placesOccupees;
    }

    public void cancel() {
        if (statut == ProjectionStatus.ANNULEE) {
            return;
        }
        statut = ProjectionStatus.ANNULEE;
    }

    public Long getId() {
        return id;
    }

    public Movie getFilm() {
        return film;
    }

    public String getNomSalle() {
        return nomSalle;
    }

    public LocalDateTime getDateHeure() {
        return dateHeure;
    }

    public BigDecimal getTarifUnitaire() {
        return tarifUnitaire;
    }

    public int getPlacesTotales() {
        return placesTotales;
    }

    public int getPlacesRestantes() {
        return placesRestantes;
    }

    public ProjectionStatus getStatut() {
        return statut;
    }
}
