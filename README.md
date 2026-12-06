# Ciné-Résa

Application de réservation de cinéma conçue en microservices. Les jalons V0 à
V6 sont implémentés : CRUD films/séances et utilisateurs, infrastructure
Spring Cloud, orchestration de réservation, paiement simulé, notifications
asynchrones par RabbitMQ, résilience, idempotence et limitation de débit.

## État d'avancement

- **V0** : architecture cible et modèle initial documentés dans [`docs/architecture.md`](docs/architecture.md).
- **V1** : `service-films` et `service-utilisateurs` implémentent leur CRUD ; collection Postman et tests API inclus.
- **V2** : Eureka fourni sur le port 8761.
- **V3** : Config Server sur 8888 et Gateway sur 8080, routage par découverte.
- **V4** : `service-reservations` orchestre la réservation via OpenFeign ;
  inventaire atomique, QR code, paiement et compensations.
- **V5** : événements durables RabbitMQ et `service-notifications` envoie les
  courriels via SMTP local (MailHog).
- **V6** : circuits de résilience et timeouts pour les appels de lecture,
  clés `Idempotency-Key` pour les créations de réservation/paiement, et
  limitation globale de débit par IP via Redis.
- **V7** : saga Kafka à réaliser ; consulter
  [`CHECKLIST_AVANCEMENT.md`](CHECKLIST_AVANCEMENT.md).

## Prérequis

- JDK 21 ou supérieur compatible avec Spring Boot 3
- Docker Compose v2 pour démarrer PostgreSQL, RabbitMQ, MailHog et Redis

Maven est téléchargé automatiquement par le Wrapper lors de sa première
utilisation. Sous Windows, vérifier que `JAVA_HOME` pointe vers le dossier du
JDK installé avant d'utiliser `mvnw.cmd`.

## Démarrer les bases

À la racine du dépôt :

```powershell
$env:FILMS_DB_PASSWORD = Read-Host "Mot de passe de la base films"
$env:USERS_DB_PASSWORD = Read-Host "Mot de passe de la base utilisateurs"
$env:RESERVATIONS_DB_PASSWORD = Read-Host "Mot de passe de la base réservations"
$env:PAYMENTS_DB_PASSWORD = Read-Host "Mot de passe de la base paiements"
docker compose up -d db-films db-utilisateurs db-reservations db-paiements
```

Deux bases séparées sont exposées sur `localhost:5433` (films) et
`localhost:5434` (utilisateurs), `localhost:5435` (réservations) et
`localhost:5436` (paiements). Les mots de passe ne sont pas stockés dans le
dépôt. Saisir les variables requises dans chaque terminal qui lance un service.

Pour le jalon V5, démarrer également RabbitMQ et MailHog :

```powershell
$env:RABBITMQ_PASSWORD = Read-Host "Mot de passe RabbitMQ"
docker compose up -d rabbitmq mailhog
```

RabbitMQ : `localhost:5672` (console `http://localhost:15672`).
MailHog : SMTP `localhost:1025`, boîte de réception
`http://localhost:8025`. Le compte RabbitMQ par défaut est `cineresa` ;
`RABBITMQ_USERNAME` permet de le modifier.

Pour V6, démarrer Redis avec un mot de passe défini dans le terminal :

```powershell
$env:REDIS_PASSWORD = Read-Host "Mot de passe Redis"
docker compose up -d redis
```

La Gateway utilise Redis pour limiter le débit à 10 requêtes par seconde avec
un burst de 20 par adresse IP. Définir aussi `REDIS_PASSWORD` dans le terminal
qui lance la Gateway. Les appels traversant la Gateway sont soumis à cette
limite.

## Ordre de démarrage (V2/V3)

Lancer les composants d'infrastructure dans des terminaux distincts, depuis la
racine du dépôt :

```powershell
.\mvnw.cmd -pl infra/config-server spring-boot:run
.\mvnw.cmd -pl infra/eureka-server spring-boot:run
.\mvnw.cmd -pl infra/api-gateway spring-boot:run
```

Le Config Server lit les fichiers de `config-repo/` en mode natif. Les services
métier, le service de notifications et la Gateway y récupèrent leur
configuration ; le repli local est conservé si le Config Server n'est pas
disponible.

- Eureka : `http://localhost:8761`
- Config Server (exemple) : `http://localhost:8888/service-films/default`
- Health Gateway : `http://localhost:8080/actuator/health`

La Gateway route les requêtes vers les services enregistrés :

- `/api/service-films/movies` et `/api/service-films/projections`
- `/api/service-utilisateurs/users`
- `/api/service-reservations/reservations`
- `/api/service-paiements/payments`

Lancer ensuite chaque service métier dans son propre terminal. Les variables de
mot de passe doivent être définies dans le terminal qui lance le service :

```powershell
$env:FILMS_DB_PASSWORD = Read-Host "Mot de passe de la base films"
.\mvnw.cmd -pl services/service-films spring-boot:run
```

```powershell
$env:USERS_DB_PASSWORD = Read-Host "Mot de passe de la base utilisateurs"
.\mvnw.cmd -pl services/service-utilisateurs spring-boot:run
```

```powershell
$env:RESERVATIONS_DB_PASSWORD = Read-Host "Mot de passe de la base réservations"
$env:RABBITMQ_PASSWORD = Read-Host "Mot de passe RabbitMQ"
.\mvnw.cmd -pl services/service-reservations spring-boot:run
```

```powershell
$env:PAYMENTS_DB_PASSWORD = Read-Host "Mot de passe de la base paiements"
.\mvnw.cmd -pl services/service-paiements spring-boot:run
```

```powershell
$env:RABBITMQ_PASSWORD = Read-Host "Mot de passe RabbitMQ"
.\mvnw.cmd -pl services/service-notifications spring-boot:run
```

`service-reservations` publie les événements de confirmation, d'annulation et
de remboursement. Les files RabbitMQ sont durables ; l'arrêt de
`service-notifications` ne bloque donc pas une réservation et les notifications
attendent dans le broker. Après son redémarrage, vérifier leur réception dans
MailHog.

Pour démontrer un refus de paiement, définir `PAYMENT_FORCE_DECLINE=true` dans
le terminal qui lance `service-paiements`. Remettre ensuite cette variable à
`false` pour le parcours nominal.

Pour tester le load balancing, démarrer une seconde instance sur un autre port
depuis PowerShell, avec le même nom Eureka :

```powershell
$env:SERVER_PORT = "8085"
.\mvnw.cmd -pl services/service-films spring-boot:run
```

## Compiler et tester

```powershell
.\mvnw.cmd test
```

Les tests utilisent H2 en mémoire et ne nécessitent pas PostgreSQL.

## Démarrer directement les services V1 (sans infrastructure)

Si Eureka et la Gateway ne sont pas démarrés, lancer les services directement
dans deux terminaux distincts :

```powershell
$env:FILMS_DB_PASSWORD = Read-Host "Mot de passe de la base films"
.\mvnw.cmd -pl services/service-films spring-boot:run
```

```powershell
$env:USERS_DB_PASSWORD = Read-Host "Mot de passe de la base utilisateurs"
.\mvnw.cmd -pl services/service-utilisateurs spring-boot:run
```

- Films et séances : `http://localhost:8081`
- Utilisateurs : `http://localhost:8084`

Les paramètres de connexion peuvent être surchargés avec `FILMS_DB_URL`,
`FILMS_DB_USERNAME`, `FILMS_DB_PASSWORD`, `USERS_DB_URL`,
`USERS_DB_USERNAME`, `USERS_DB_PASSWORD`, `RESERVATIONS_DB_URL`,
`RESERVATIONS_DB_USERNAME`, `RESERVATIONS_DB_PASSWORD`, `PAYMENTS_DB_URL`,
`PAYMENTS_DB_USERNAME`, `PAYMENTS_DB_PASSWORD`, `RABBITMQ_HOST`,
`RABBITMQ_PORT`, `RABBITMQ_USERNAME` et `RABBITMQ_PASSWORD`.
La Gateway accepte aussi `REDIS_HOST`, `REDIS_PORT` et `REDIS_PASSWORD`.

## Réserver une séance (V4)

L'API de réservation est accessible directement sur le port 8082 ou par la
Gateway sur `/api/service-reservations/reservations`. Exemple :

```json
{
  "userId": 7,
  "projectionId": 12,
  "nombrePlaces": 2
}
```

Le montant est calculé par le serveur. Le service vérifie que l'utilisateur est
actif, bloque atomiquement le stock, enregistre la réservation en attente,
demande le paiement simulé, puis confirme et génère le QR code. Une séance
gratuite est confirmée sans créer de paiement.

La collection [`postman/V4-reservation.postman_collection.json`](postman/V4-reservation.postman_collection.json)
contient les préparatifs, le parcours nominal, les erreurs, le refus simulé et
l'annulation avec remboursement.

`POST /reservations/{id}/cancel` déclenche la compensation ; les places sont
libérées une seule fois et un paiement encaissé est remboursé.

### Résilience et idempotence (V6)

Les créations de réservation et de paiement exigent un en-tête
`Idempotency-Key` non vide (128 caractères maximum). Réutiliser la même clé
avec le même contenu renvoie la ressource existante ; avec un contenu différent,
la requête échoue avec `409 IDEMPOTENCY_KEY_REUSED`. Chaque nouvelle opération
doit utiliser une clé unique. Exemple :

```http
Idempotency-Key: reservation-client-unique-001
```

Les lectures de l'utilisateur et de la séance lors de la réservation ont un
timeout Feign de 2 s à la connexion et 3 s en lecture, un retry limité avec
backoff et un circuit breaker. Une panne distante est renvoyée explicitement
en `503` ; un utilisateur ou une séance absente reste une erreur `404`.
Les appels d'écriture (inventaire et paiement) ne sont pas automatiquement
réessayés, afin d'éviter de répéter un effet métier.

La collection
[`postman/V6-resilience-idempotency.postman_collection.json`](postman/V6-resilience-idempotency.postman_collection.json)
contient les scénarios d'idempotence. Les vérifications de rate limiting et
d'ouverture des circuits requièrent les services et Redis démarrés.

## API V1

| Service | Méthode et chemin | Fonction |
|---|---|---|
| Films | `POST /movies`, `GET /movies`, `GET /movies/{id}`, `PUT /movies/{id}`, `DELETE /movies/{id}` | CRUD films |
| Films | `POST /projections`, `GET /projections?filmId={id}`, `GET /projections/{id}`, `PUT /projections/{id}`, `DELETE /projections/{id}` | CRUD séances |
| Utilisateurs | `POST /users`, `GET /users`, `GET /users/{id}`, `PUT /users/{id}`, `DELETE /users/{id}` | CRUD ; DELETE désactive l'utilisateur |

Les créations répondent `201`, les suppressions réussies `204`. Les erreurs
renvoient un corps commun avec `timestamp`, `status`, `error`, `code`,
`message` et `path`. Les entrées invalides répondent `400`, les ressources
introuvables `404` et les conflits `409`.

### Exemple — créer un film

```json
{
  "titre": "Le Voyage",
  "dureeMinutes": 112,
  "genre": "Aventure",
  "ageMinimum": 10
}
```

### Exemple — créer une séance

```json
{
  "filmId": 1,
  "nomSalle": "Salle 1",
  "dateHeure": "2030-06-15T20:30:00",
  "tarifUnitaire": 12.00,
  "placesTotales": 120
}
```

Les places disponibles sont initialisées au nombre total de places. La date de
séance doit être dans le futur ; un film avec des séances ne peut pas être
supprimé.

### Exemple — créer un utilisateur

```json
{
  "nom": "Amal Benali",
  "email": "amal@example.com",
  "role": "SPECTATEUR"
}
```

`DELETE /users/{id}` réalise une désactivation (`actif = false`) plutôt qu'une
suppression physique.
