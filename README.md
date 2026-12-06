# Ciné-Résa — jalon V7

Branche `v7-kafka` du projet de réservation de cinéma. Elle repart d'une base
V3 reconstruite (le dépôt ne contenait pas de tag V3 historique) et implémente
une saga de réservation asynchrone avec Kafka. Les jalons V4 à V6 ont été
réalisés séparément sur `main`; V7 remplace ici l'orchestration synchrone et
RabbitMQ par les événements Kafka.

## Architecture

- `service-reservations` coordonne la saga et expose l'API de réservation.
- `service-films` valide les projections et gère localement l'inventaire.
- `service-paiements` encaisse, refuse ou rembourse les paiements.
- `service-notifications` envoie les courriels depuis les événements Kafka.
- Les lectures de l'utilisateur et de la projection restent synchrones via
  Feign; les écritures interservices sont événementielles.
- Chaque service conserve sa propre base PostgreSQL. Outbox et
  `processed_events` assurent la publication et la déduplication locale.
- Le Gateway utilise Eureka, Redis pour la limitation de débit et le Config
  Server pour la configuration externalisée.

```mermaid
flowchart LR
    Client --> Gateway[API Gateway]
    Gateway --> Eureka[Eureka]
    Gateway --> Films[service-films]
    Gateway --> Users[service-utilisateurs]
    Gateway --> Reservations[service-reservations]
    Gateway --> Payments[service-paiements]
    Config[Config Server] -.-> Gateway
    Config -.-> Films
    Config -.-> Reservations
    Config -.-> Payments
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
```

Les services écoutent les ports 8081 (films), 8082 (réservations), 8083
(paiements), 8084 (utilisateurs), 8086 (notifications) et 8080 (Gateway).
Eureka utilise 8761 et le Config Server 8888.

## Prérequis

- JDK 21 ou supérieur compatible avec Spring Boot 3
- Docker Compose v2
- Maven est fourni par le Wrapper du dépôt

Sous Windows, vérifier que `JAVA_HOME` pointe vers un JDK valide. Dans chaque
terminal PowerShell qui démarre un service, définir la variable de mot de passe
de sa base avant de lancer Maven. Démarrer Docker Desktop avec le moteur Linux,
puis vérifier que le démon répond :

```powershell
docker info --format '{{.ServerVersion}}'
```

Si cette commande échoue avec une erreur de connexion au pipe Docker, attendre
que Docker Desktop soit prêt avant d'exécuter Compose.

## Démarrer l'infrastructure

Depuis la racine du dépôt, saisir des mots de passe locaux (non versionnés) puis
démarrer PostgreSQL, Kafka, Redis et MailHog :

```powershell
$env:FILMS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL films"
$env:USERS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL utilisateurs"
$env:RESERVATIONS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL réservations"
$env:PAYMENTS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL paiements"
$env:NOTIFICATIONS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL notifications"
$env:REDIS_PASSWORD = Read-Host "Mot de passe Redis"
docker compose up -d
```

Ports locaux : PostgreSQL 5433–5437, Kafka 9092, Redis 6379, MailHog SMTP
1025 et interface MailHog http://localhost:8025. Les six variables doivent
être présentes lors de chaque appel Compose, car Compose évalue le fichier
entier.

## Démarrer les applications

Lancer chaque commande dans un terminal séparé, depuis la racine, dans cet
ordre :

```powershell
.\mvnw.cmd -pl infra/config-server spring-boot:run
.\mvnw.cmd -pl infra/eureka-server spring-boot:run
```

Puis les services métier et le Gateway. Définir la variable de base indiquée
dans chaque terminal avant la commande correspondante :

```powershell
$env:FILMS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL films"
.\mvnw.cmd -pl services/service-films spring-boot:run
```

```powershell
$env:USERS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL utilisateurs"
.\mvnw.cmd -pl services/service-utilisateurs spring-boot:run
```

```powershell
$env:RESERVATIONS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL réservations"
.\mvnw.cmd -pl services/service-reservations spring-boot:run
```

```powershell
$env:PAYMENTS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL paiements"
.\mvnw.cmd -pl services/service-paiements spring-boot:run
```

```powershell
$env:NOTIFICATIONS_DB_PASSWORD = Read-Host "Mot de passe PostgreSQL notifications"
.\mvnw.cmd -pl services/service-notifications spring-boot:run
```

```powershell
$env:REDIS_PASSWORD = Read-Host "Mot de passe Redis"
.\mvnw.cmd -pl infra/api-gateway spring-boot:run
```

## API V7

Passer par le Gateway sur `http://localhost:8080`. Exemple de création
asynchrone :

```http
POST /api/service-reservations/reservations
Idempotency-Key: reservation-client-001
Content-Type: application/json

{"userId":1,"projectionId":1,"nombrePlaces":2}
```

La réponse `202 Accepted` contient une réservation initialement en attente.
Lire `GET /api/service-reservations/reservations/{id}` jusqu'à sa confirmation
ou son annulation. Une même clé d'idempotence avec la même requête rejoue la
réservation existante; la réutiliser avec un autre contenu est un conflit.

Annuler une réservation :
`POST /api/service-reservations/reservations/{id}/cancel`.
Annuler une séance (publie `screening-cancelled`) :
`POST /api/service-films/projections/{id}/cancel`.

Pour simuler un refus de paiement, définir
`$env:PAYMENT_FORCE_DECLINE = "true"` dans le terminal qui lance
`service-paiements`. MailHog permet de consulter les courriels reçus.

## Événements et fiabilité

Les topics sont préfixés par `cineresa.`. Les clés Kafka sont le
`reservationId`, sauf `screening-cancelled` qui utilise le `projectionId`.
Les publications locales passent par une outbox; chaque consommateur
enregistre l'identifiant d'événement traité dans sa propre transaction.
Après trois tentatives avec délai, les erreurs de consommation sont routées
vers le topic source suffixé `.DLT`.

## Compiler et tester

```powershell
.\mvnw.cmd test
.\mvnw.cmd -DskipTests package
```

Les tests automatisés utilisent H2 et des doubles pour les appels Feign et le
transport SMTP; ils ne remplacent pas une validation bout en bout avec Kafka,
PostgreSQL, Redis et MailHog.

## Historique et avancement

Le dépôt initial ne contenait pas de tag V3. Pour respecter le point de départ
exigé pour V7, une base V3 a été reconstruite et documentée avant de créer
`v7-kafka`. Voir [CHECKLIST_AVANCEMENT.md](./CHECKLIST_AVANCEMENT.md) pour le
détail des jalons réalisés et des validations encore à effectuer, et
[docs/architecture.md](./docs/architecture.md) pour le flux de la saga.
