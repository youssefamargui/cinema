package fr.cineresa.films.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "movies")
public class Movie {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String titre;

    @Column(nullable = false)
    private int dureeMinutes;

    @Column(nullable = false, length = 80)
    private String genre;

    @Column(nullable = false)
    private int ageMinimum;

    protected Movie() {
    }

    public Movie(String titre, int dureeMinutes, String genre, int ageMinimum) {
        this.titre = titre;
        this.dureeMinutes = dureeMinutes;
        this.genre = genre;
        this.ageMinimum = ageMinimum;
    }

    public void update(String titre, int dureeMinutes, String genre, int ageMinimum) {
        this.titre = titre;
        this.dureeMinutes = dureeMinutes;
        this.genre = genre;
        this.ageMinimum = ageMinimum;
    }

    public Long getId() {
        return id;
    }

    public String getTitre() {
        return titre;
    }

    public int getDureeMinutes() {
        return dureeMinutes;
    }

    public String getGenre() {
        return genre;
    }

    public int getAgeMinimum() {
        return ageMinimum;
    }
}
