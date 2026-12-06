# Ciné-Résa — suivi selon les livrables V0 à V7

Cette checklist suit les critères détaillés du cahier des charges. Une case
cochée signifie que le code ou le livrable existe; les vérifications réelles
avec Postman et les services démarrés sont séparées.

**Branches :** `main` contient les jalons V0 à V6 (dernier commit V6 :
`75e1a43`). `v7-kafka` repart de la base V3 reconstruite et implémente V7;
les anciennes implémentations V4 à V6 ne sont donc pas fusionnées dans cette
branche. La branche `v7-kafka` et le tag reconstruit `V3` sont publiés sur
`origin`.

## Phase V0 — Conception & documentation d'architecture

- [x] Schéma global des services, de leurs bases, du Gateway, d'Eureka, du
  Config Server et du broker dans le README et
  [docs/architecture.md](./docs/architecture.md).
- [x] Diagrammes de classes par microservice dans
  [docs/architecture.md](./docs/architecture.md), avec distinction entre
  relations JPA locales et identifiants distants sans clé étrangère.
- [x] README avec prérequis, schéma, ports, variables, ordre de démarrage et
  instructions d'API.
- [ ] Refaire l'installation complète sur une machine propre.

### Schéma d'architecture globale

```mermaid
flowchart LR
    Client --> Gateway[API Gateway]
    Gateway --> Eureka[Eureka Server]
    Gateway --> Films[service-films]
    Gateway --> Users[service-utilisateurs]
    Gateway --> Reservations[service-reservations]
    Gateway --> Payments[service-paiements]
    Config[Config Server] -. configuration .-> Gateway
    Config -. configuration .-> Films
    Config -. configuration .-> Users
    Config -. configuration .-> Reservations
    Config -. configuration .-> Payments
    Reservations -->|lectures Feign| Users
    Reservations -->|lectures Feign| Films
    Reservations <--> Kafka[(Kafka)]
    Films <--> Kafka
    Payments <--> Kafka
    Notifications --> Kafka
    Films --> FilmsDB[(DB films)]
    Users --> UsersDB[(DB utilisateurs)]
    Reservations --> ReservationsDB[(DB réservations)]
    Payments --> PaymentsDB[(DB paiements)]
    Notifications --> NotificationsDB[(DB notifications)]
    Notifications --> MailHog[SMTP / MailHog]
```

### Diagrammes de classes par microservice

`service-films` — le lien Film–Projection et le lien Projection–Allocation
sont locaux; `reservationId` est une référence distante sans clé étrangère.

```mermaid
classDiagram
    class Movie {
      Long id
      String titre
      int dureeMinutes
    }
    class Projection {
      Long id
      Movie film
      int placesTotales
      int placesRestantes
      ProjectionStatus statut
    }
    class SeatAllocation {
      Long reservationId
      Projection projection
      int nombrePlaces
      SeatAllocationStatus statut
    }
    class CancelledReservation {
      Long reservationId
    }
    Movie "1" --> "0..*" Projection : JPA locale
    Projection "1" --> "0..*" SeatAllocation : JPA locale
    note for SeatAllocation "reservationId externe; aucun FK vers reservations"
    note for CancelledReservation "reservationId externe; aucun FK"
```

`service-utilisateurs` — aucune association persistée vers un autre service.

```mermaid
classDiagram
    class User {
      Long id
      String nom
      String email
      UserRole role
      boolean actif
    }
```

`service-reservations` — `userId`, `projectionId` et `paymentId` sont des
identifiants distants; aucune relation JPA ni clé étrangère inter-base.

```mermaid
classDiagram
    class Reservation {
      Long id
      Long userId
      Long projectionId
      Long paymentId
      String userEmail
      int nombrePlaces
      BigDecimal montant
      ReservationStatus statut
      String codeQR
      String idempotencyKey
    }
    class OutboxEvent {
      UUID eventId
      String topic
      Instant publishedAt
    }
    class ProcessedEvent {
      UUID eventId
      String consumer
    }
    note for Reservation "userId/projectionId/paymentId sont des références externes; aucun FK"
```

`service-paiements` — `reservationId` est une clé métier unique dans la base
locale, pas une clé étrangère vers les réservations.

```mermaid
classDiagram
    class Payment {
      Long id
      Long reservationId
      BigDecimal montant
      PaymentMethod moyen
      PaymentStatus statut
    }
    class CancelledPaymentReservation {
      Long reservationId
    }
    class OutboxEvent {
      UUID eventId
      String topic
      Instant publishedAt
    }
    class ProcessedEvent {
      UUID eventId
      String consumer
    }
    note for Payment "reservationId unique; identifiant distant, aucun FK"
    note for CancelledPaymentReservation "reservationId distant; aucun FK"
```

`service-notifications` — le service ne persiste pas de réservation; il
déduplique les événements reçus et lit leurs références comme données de
message.

```mermaid
classDiagram
    class ProcessedEvent {
      UUID eventId
      String consumer
    }
    class SagaEvent {
      UUID eventId
      String type
      Long reservationId
      String recipient
      String codeQR
    }
    class NotificationConsumer
    NotificationConsumer ..> SagaEvent : consomme Kafka
    note for SagaEvent "reservationId est une référence de message, aucun FK"
```

## Phase V1 — Implémentation métier & modèle de données

- [x] Architecture Entity → Repository → Service → Controller présente dans
  les services métier.
- [x] Bases PostgreSQL séparées par service.
- [x] DTO d'entrée et validation des champs.
- [x] Opérations films, séances et utilisateurs présentes; la suppression d'un
  utilisateur est une désactivation logique.
- [x] Collection Postman V1 structurée et sauvegardée :
  [V1-crud.postman_collection.json](./postman/V1-crud.postman_collection.json).
- [ ] Exécuter la collection via Postman contre les services démarrés et
  sauvegarder le rapport de résultats. Les tests Maven ne remplacent pas cette
  validation demandée.

## Phases V2 & V3 — Services de base

- [x] Clients Eureka configurés avec des noms de services cohérents.
- [ ] Démarrer les services, vérifier chaque instance `UP` dans Eureka et
  conserver une preuve.
- [x] Gateway configurée avec routage dynamique `lb://`.
- [ ] Ajouter/exécuter les requêtes Postman pré-enregistrées pour les routes
  Gateway et le load balancing; aucune collection V2/V3 dédiée n'est encore
  présente.
- [x] Fichiers externalisés dans `config-repo/` avec des noms d'applications
  cohérents.
- [ ] Vérifier en direct que chaque service charge sa configuration distante.

## Phase V4 — Communication synchrone (OpenFeign), sur `main`

- [x] Clients Feign typés avec DTO dédiés pour les services concernés.
- [x] Références utilisateur, séance, inventaire et paiement vérifiées lors
  des opérations interservices; réponses et erreurs distantes mappées.
- [x] Endpoint de consultation enrichie qui agrège les données via Feign.
- [ ] Créer une collection Postman V4 pré-enregistrée et exécuter les scénarios
  d'agrégation et de cohérence interservices. Aucune collection V4 dédiée
  n'est encore présente.

## Phase V5 — Asynchrone (broker / notification), sur `main`

- [x] Broker RabbitMQ et service de notification avec composants Publisher et
  Consumer implémentés.
- [x] La branche V7 remplace ce flux RabbitMQ par Kafka, avec outbox et
  consommateurs.
- [ ] Démontrer le cycle réel : événement métier → broker → consommateur →
  message reçu dans MailHog. Le démon Docker n'était pas démarré lors de la
  dernière tentative.

## Phase V6 — Résilience, erreurs et idempotence, sur `main`

- [x] Circuit Breaker, Retry et timeouts configurés sur les lectures Feign
  utilisateur et séance (au moins deux appels).
- [x] Gestion centralisée des erreurs via `ControllerAdvice`.
- [x] Idempotence des créations de réservations et de paiements.
- [x] Tests automatisés des chemins principaux passés sur `main`.
- [ ] Démontrer avec Postman les reprises, l'ouverture du circuit, les erreurs
  centralisées et les relectures idempotentes sur des services démarrés.
- Caffeine cache est optionnel et n'est pas requis pour valider V6.

## V7 — Saga événementielle Kafka, sur `v7-kafka`

- [x] Base V3 reconstruite et taguée `V3`; branche V7 créée depuis cette base.
- [x] Coordinateur de saga dans `service-reservations`; lectures Feign
  synchrones, écritures interservices événementielles.
- [x] Outbox transactionnelle et publication dans les services films,
  réservations et paiements.
- [x] `processed_events` enregistré avec les transitions métier.
- [x] Allocation/libération des places idempotente et protection contre les
  demandes tardives.
- [x] Paiements idempotents, refus simulable, remboursement et protection
  contre le paiement après annulation.
- [x] Notifications Kafka et configuration MailHog.
- [x] Retry avec backoff puis routage vers les topics `.DLT`.
- [x] Rate limiting Redis conservé dans le Gateway.
- [x] Tests couvrant confirmation/QR, places insuffisantes, refus, annulation,
  remboursement, doublons et paiement tardif.
- [x] Suite Maven complète et packaging réussis : 17 tests, zéro échec.
- [x] `docker compose config --quiet` validé avec des valeurs locales
  temporaires.
- [x] Branche V7 et tag reconstruit `V3` publiés sur `origin`.
- [ ] Démarrer Kafka, Redis, PostgreSQL, MailHog et les applications.
- [ ] Exécuter les sept scénarios V7 bout en bout et conserver les preuves.
- [ ] Vérifier un message réellement routé en `.DLT` et sa récupération après
  redémarrage.

## Prérequis Compose / blocage actuel

Compose requiert `FILMS_DB_PASSWORD`, `USERS_DB_PASSWORD`,
`RESERVATIONS_DB_PASSWORD`, `PAYMENTS_DB_PASSWORD`,
`NOTIFICATIONS_DB_PASSWORD` et `REDIS_PASSWORD`. Ces valeurs locales ne sont
pas versionnées. Le refus de paiement se simule avec
`PAYMENT_FORCE_DECLINE=true` dans le processus de `service-paiements`.

La configuration Compose est valide, mais le moteur Docker Linux n'était pas
actif (`dockerDesktopLinuxEngine` indisponible). Les validations qui exigent
des services démarrés restent donc non vérifiées.
