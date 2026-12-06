# Architecture — Ciné-Résa V7

## Vue d'ensemble

La Gateway route les requêtes vers les services enregistrés dans Eureka. Le
Config Server fournit les configurations partagées. Les services métier
possèdent chacun leur propre base PostgreSQL; Kafka transporte les commandes
et événements de la saga. Redis applique la limitation de débit du Gateway.

```mermaid
flowchart LR
    Client --> Gateway[API Gateway]
    Gateway --> Eureka[Eureka Server]
    Gateway --> Reservations[service-reservations]
    Gateway --> Films[service-films]
    Gateway --> Users[service-utilisateurs]
    Gateway --> Payments[service-paiements]
    Config[Config Server] -. configuration .-> Gateway
    Config -. configuration .-> Reservations
    Config -. configuration .-> Films
    Config -. configuration .-> Payments
    Redis[(Redis)] --> Gateway
    Reservations -->|lectures Feign| Users
    Reservations -->|lectures Feign| Films
    Reservations <--> Kafka[(Kafka)]
    Films <--> Kafka
    Payments <--> Kafka
    Notifications --> Kafka
    Reservations --> ReservationsDB[(PostgreSQL réservations)]
    Films --> FilmsDB[(PostgreSQL films)]
    Users --> UsersDB[(PostgreSQL utilisateurs)]
    Payments --> PaymentsDB[(PostgreSQL paiements)]
    Notifications --> NotificationsDB[(PostgreSQL notifications)]
    Notifications --> MailHog[SMTP / MailHog]
```

| Composant | Port | Responsabilité |
|---|---:|---|
| Config Server | 8888 | Configuration externalisée depuis `config-repo/` |
| Eureka Server | 8761 | Découverte des instances |
| API Gateway | 8080 | Routage et rate limiting Redis |
| service-films | 8081 | Films, séances et inventaire local |
| service-reservations | 8082 | API et coordination de la saga |
| service-paiements | 8083 | Encaissement et remboursement |
| service-utilisateurs | 8084 | Comptes et état des utilisateurs |
| service-notifications | 8086 | Notifications email Kafka |
| Kafka | 9092 | Transport des événements et commandes |
| MailHog | 1025 / 8025 | SMTP local / interface des messages |

## Saga de réservation

Les appels synchrones sont limités à la validation en lecture de l'utilisateur
et de la séance au moment de la demande. Les modifications d'état entre
services se font par événements :

```mermaid
sequenceDiagram
    participant C as Client
    participant R as service-reservations
    participant F as service-films
    participant P as service-paiements
    participant N as service-notifications
    C->>R: POST réservation + Idempotency-Key
    R->>R: vérifie user/projection (lectures Feign)
    R->>R: persiste en attente + outbox
    R-->>C: 202 Accepted
    R->>F: reservation-requested
    alt Places disponibles
        F->>F: réserve les places + outbox
        F->>R: seats-reserved
        R->>R: payment-requested + outbox
        R->>P: payment-requested
        alt Paiement accepté
            P->>P: encaisse + outbox
            P->>R: payment-succeeded
            R->>R: confirme + génère QR + outbox
            R->>N: reservation-confirmed
            N->>N: envoie le courriel
        else Paiement refusé
            P->>R: payment-failed
            R->>F: reservation-cancelled (libération)
        end
    else Places insuffisantes
        F->>R: seats-rejected
        R->>R: annule; aucune demande de paiement
    end
```

Une annulation de séance émet `screening-cancelled`, avec la clé Kafka
`projectionId`. Le coordinateur annule les réservations concernées. Les
événements `reservation-cancelled` libèrent les places et déclenchent un
remboursement uniquement si un paiement a été encaissé. Un succès de paiement
tardif après annulation déclenche à nouveau une compensation.

## Événements Kafka

Les topics sont préfixés par `cineresa.` :

- Réservation et inventaire : `reservation-requested`, `seats-reserved`,
  `seats-rejected`, `reservation-cancelled`, `screening-cancelled`.
- Paiement : `payment-requested`, `payment-succeeded`, `payment-failed`,
  `payment-refunded`.
- Notification : `reservation-confirmed`, `reservation-cancelled`,
  `payment-refunded`.

La clé est `reservationId`, à l'exception de `screening-cancelled`, qui est
partitionné par `projectionId`. Le contrat commun porte un identifiant unique,
les références métier, le destinataire, le nombre de places, le montant, le
moyen de paiement, le QR code et le motif selon l'événement.

## Transactions et fiabilité

- Chaque service écrit dans sa base locale uniquement; aucune transaction
  distribuée n'est utilisée.
- L'outbox est écrite dans la transaction métier puis publiée par un relais
  après le commit. Un arrêt après l'ack Kafka mais avant le marquage de l'outbox
  peut republier l'événement : les consommateurs dédupliquent avec son
  `eventId`.
- Chaque consommateur enregistre `processed_events` dans la même transaction
  que sa modification d'état et sa nouvelle outbox.
- Les consommateurs réessaient trois fois avec un délai fixe d'une seconde,
  puis délèguent l'échec au topic `.DLT` correspondant.
- L'inventaire réserve les places avec une mise à jour conditionnelle en base;
  les allocations sont indexées par réservation. Les tombstones empêchent
  qu'une demande tardive réalloue les places après annulation.
- Les paiements sont uniques par réservation. Un tombstone d'annulation empêche
  qu'une demande de paiement reçue après annulation soit encaissée.
- Le transport SMTP n'est pas transactionnel avec PostgreSQL : un crash après
  l'envoi d'un email mais avant l'enregistrement de `processed_events` peut
  entraîner un renvoi. La déduplication protège le traitement Kafka, pas
  l'exactly-once d'un serveur email externe.

## Modèle de données

Chaque service est propriétaire de ses entités et de son schéma. Les
identifiants de services distants restent des références, sans clé étrangère
inter-base.

```mermaid
classDiagram
    class Reservation {
      Long id
      Long userId
      Long projectionId
      int nombrePlaces
      BigDecimal montant
      ReservationStatus statut
      String codeQR
    }
    class Projection {
      Long id
      int placesTotales
      int placesRestantes
      ProjectionStatus statut
    }
    class SeatAllocation {
      Long reservationId
      int nombrePlaces
      SeatAllocationStatus statut
    }
    class Payment {
      Long id
      Long reservationId
      BigDecimal montant
      PaymentStatus statut
    }
    class OutboxEvent {
      UUID eventId
      String topic
      String payload
      Instant publishedAt
    }
    class ProcessedEvent {
      UUID eventId
      String consumer
    }
    Projection "1" --> "0..*" SeatAllocation
    Reservation ..> Projection : projectionId
    Payment ..> Reservation : reservationId
```

## Jalons

La branche `v7-kafka` est construite sur une base V3 reconstruite : le
repository initial ne contenait pas de référence historique V3. Les
implémentations V4 à V6 restent sur `main`; V7 utilise l'architecture V3 et
remplace leurs mécanismes de réservation/paiement/notification par cette saga.
Le détail de statut et les validations restantes figurent dans
[CHECKLIST_AVANCEMENT.md](../CHECKLIST_AVANCEMENT.md).
