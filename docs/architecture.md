# Architecture — Ciné-Résa, base V3

## Vue d'ensemble

La Gateway reçoit les requêtes client et découvre les services via Eureka.
Le Config Server centralise la configuration. Les bases de données restent
privées à chaque service métier.

```mermaid
flowchart LR
    Client --> Gateway[API Gateway]
    Gateway --> Eureka[Eureka Server]
    Gateway --> Films[service-films]
    Gateway --> Users[service-utilisateurs]
    Config[Config Server] -. configuration .-> Gateway
    Config -. configuration .-> Films
    Config -. configuration .-> Users
    Films --> FilmsDB[(PostgreSQL films)]
    Users --> UsersDB[(PostgreSQL utilisateurs)]
```

| Composant | Port | Responsabilité |
|---|---:|---|
| Config Server | 8888 | Configuration externalisée depuis `config-repo/` |
| Eureka Server | 8761 | Découverte des instances |
| API Gateway | 8080 | Routage vers les services métier |
| service-films | 8081 | CRUD films et séances |
| service-utilisateurs | 8084 | CRUD et désactivation des utilisateurs |

## Modèle métier V1

```mermaid
classDiagram
    class Movie {
      Long id
      String titre
      int dureeMinutes
      String genre
      int ageMinimum
    }
    class Projection {
      Long id
      String nomSalle
      LocalDateTime dateHeure
      BigDecimal tarifUnitaire
      int placesTotales
      int placesRestantes
      ProjectionStatus statut
    }
    class User {
      Long id
      String nom
      String email
      UserRole role
      boolean actif
    }
    Movie "1" --> "0..*" Projection : relation JPA locale
```

Les références vers d'autres services sont des identifiants, pas des clés
étrangères inter-bases. Chaque service suit les couches Controller → Service →
Repository → Entity et échange des DTO validés.

## Jalons de cette base

- V0 : architecture et modèle documentés.
- V1 : CRUD films, séances et utilisateurs, avec une base PostgreSQL par service.
- V2 : enregistrement dynamique des instances auprès d'Eureka.
- V3 : configuration externalisée et routage de la Gateway via Eureka.

La branche `v7-kafka` repart de cette base et réimplémente les opérations de
réservation, paiement et notification avec une saga événementielle Kafka.
