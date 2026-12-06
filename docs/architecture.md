# Architecture — Ciné-Résa

## V0 — vue cible

Le client doit accéder aux services par l'API Gateway. Eureka fournit la
découverte des instances ; le Config Server centralise leur configuration.
Chaque microservice métier possède sa propre base et reste seul responsable de
ses données. Les références entre services sont des identifiants validés par
appel distant, et non des clés étrangères interservices.

```mermaid
flowchart LR
    Client --> Gateway
    Gateway --> Eureka
    Gateway --> Films[service-films]
    Gateway --> Users[service-utilisateurs]
    Gateway --> Reservations[service-reservations]
    Gateway --> Payments[service-paiements]
    Films --> FilmsDB[(Base films)]
    Users --> UsersDB[(Base utilisateurs)]
    Reservations --> ReservationsDB[(Base réservations)]
    Payments --> PaymentsDB[(Base paiements)]
    Config[Config Server] -. configuration .-> Gateway
    Config -. configuration .-> Films
    Config -. configuration .-> Users
    Config -. configuration .-> Reservations
    Config -. configuration .-> Payments
    Config -. configuration .-> Notifications
    Reservations -. OpenFeign V4 .-> Films
    Reservations -. OpenFeign V4 .-> Users
    Reservations -. OpenFeign V4 .-> Payments
    Reservations -. RabbitMQ V5 / Kafka V7 .-> Broker
    Broker --> Notifications[service-notifications]
    Notifications --> SMTP[MailHog / SMTP local]
```

## Services métier implémentés

| Service | Port | Données détenues |
|---|---:|---|
| service-films | 8081 | Films et séances ; `Projection.filmId` est une relation locale |
| service-utilisateurs | 8084 | Utilisateurs, email unique et état actif |
| service-reservations | 8082 | Réservations et identifiants distants utilisateur/séance |
| service-paiements | 8083 | Paiements ; `reservationId` est une référence distante |
| service-notifications | 8086 | Aucune base ; consomme les événements RabbitMQ |

Chaque service suit les couches Controller → Service → Repository → Entity.
Les contrôleurs reçoivent et renvoient des DTO ; les entités JPA ne sont pas
exposées par l'API. Les bases PostgreSQL sont séparées.

## Modèle V1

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
      Long filmId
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
    Movie "1" --> "0..*" Projection : relation locale
```

`User.id`, `Reservation.userId`, `Reservation.projectionId`,
`Payment.reservationId` et `Reservation.paymentId` sont des identifiants distants ;
aucune de ces références ne crée de clé étrangère entre bases.

## Modèle V4

```mermaid
classDiagram
    class Reservation {
      Long id
      Long userId
      String userEmail
      Long projectionId
      int nombrePlaces
      BigDecimal montant
      ReservationStatus statut
      String codeQR
      Long paymentId
      UUID inventoryOperationId
      boolean placesLiberees
    }
    class Payment {
      Long id
      Long reservationId
      BigDecimal montant
      PaymentMethod moyen
      PaymentStatus statut
    }
    Reservation ..> User : userId distant
    Reservation ..> Projection : projectionId distant
    Reservation ..> Payment : paymentId distant
    Payment ..> Reservation : reservationId distant
```

Les appels entre services valident ces références ; elles ne sont pas des
relations JPA. L'identifiant `inventoryOperationId` permet de compenser une
allocation de places même si la création de réservation échoue.

## V4 — orchestration synchrone

```mermaid
sequenceDiagram
    participant Client
    participant R as service-reservations
    participant U as service-utilisateurs
    participant F as service-films
    participant P as service-paiements
    Client->>R: POST /reservations
    R->>U: GET /users/{id}
    R->>F: GET /projections/{id}
    R->>F: POST /seats/reserve (operationId)
    R->>R: enregistrer EN_ATTENTE_PAIEMENT
    R->>P: POST /payments
    P->>R: GET /reservations/{id}
    P-->>R: ENCAISSE ou ECHOUE
    R->>R: confirmer + générer QR
    R-->>Client: 201 CONFIRMEE
```

Le stock est modifié par une mise à jour SQL conditionnelle, qui refuse les
réservations concurrentes au-delà du nombre de places restant. Chaque
allocation porte un UUID généré par l'orchestrateur : le même UUID ne débite
pas deux fois le stock et la libération est idempotente.

Si l'encaissement échoue, l'orchestrateur annule la réservation et libère les
places. Si la réponse du service de paiement est perdue, il recherche le
paiement par `reservationId` avant de compenser. Si cette vérification est
indisponible, la réservation reste en attente et les places sont conservées :
cela évite de libérer les places alors qu'un paiement a peut-être été encaissé.
L'idempotence durable des requêtes de création est ajoutée en V6 avec une clé
unique enregistrée en base avant l'effet métier. Les appels de lecture
utilisateur et séance ont des timeouts, un retry Feign limité et un circuit
breaker ; les appels d'écriture ne sont pas réessayés automatiquement.

## V5 — notifications asynchrones

```mermaid
sequenceDiagram
    participant R as service-reservations
    participant B as RabbitMQ
    participant N as service-notifications
    participant M as MailHog
    R->>B: reservation.confirmed
    B->>N: file durable
    N->>M: SMTP
    R->>B: reservation.cancelled / payment.refunded
```

L'échange `cineresa.notifications` route les trois événements vers des files
durables distinctes. Les consommateurs réessaient trois fois ; les messages
qui échouent sont envoyés à la dead-letter queue. Un arrêt du consommateur
n'empêche pas l'orchestrateur de publier dans RabbitMQ. Les événements
contiennent une copie de l'adresse courriel au moment de la réservation afin
que l'annulation ne dépende pas d'un appel utilisateur supplémentaire.
L'outbox transactionnelle et l'idempotence des consommateurs restent prévues
pour V7.

## V6 — résilience, idempotence et limitation de débit

```mermaid
flowchart LR
    Client --> Gateway[API Gateway]
    Gateway -->|clé IP + quota| Redis[(Redis)]
    Gateway --> Reservations[service-reservations]
    Reservations -->|GET + timeout/retry/circuit| Users[service-utilisateurs]
    Reservations -->|GET + timeout/retry/circuit| Films[service-films]
    Reservations -->|POST non rejoué| Payments[service-paiements]
```

La Gateway applique un limiteur global par adresse IP via Redis : 10 jetons
par seconde, avec une capacité de rafale de 20. Les créations de réservation et
de paiement exigent une `Idempotency-Key` (128 caractères maximum), stockée
avec une contrainte d'unicité. Un rejeu identique retourne la ressource
existante ; une requête différente sous la même clé renvoie un conflit. Les
deux appels Feign de lecture ont un timeout de connexion de 2 s, un timeout de
lecture de 3 s et un circuit breaker distinct. Le retry limité avec backoff
n'est appliqué qu'aux lectures ; les opérations d'inventaire et de paiement
conservent leur logique explicite de récupération/compensation.
