# Guide de soutenance — Ciné-Résa, jalons V0 à V7

Ce guide sert à retrouver rapidement le code et à expliquer les décisions du
projet pendant une soutenance. Les chemins V0–V3 et V7 pointent vers la branche
`v7-kafka`; les chemins V4–V6 pointent vers `main`, où se trouve cette
implémentation historique.

## Avant la démonstration : quelle branche ouvrir ?

| Branche | Contenu | À utiliser pour présenter |
|---|---|---|
| `main` | V0–V6, réservation synchrone avec Feign, RabbitMQ pour V5 | V1 à V6 |
| `v7-kafka` | Base V3 reconstruite et saga Kafka V7 | V0 à V3, puis V7 |

`v7-kafka` repart du tag `V3`, reconstruit car le dépôt initial ne contenait
pas de référence V3 historique. Les implémentations V4–V6 ne sont pas
fusionnées dans cette branche. C'est cohérent avec le point de départ V3
exigé pour le travail V7. Les diagrammes sont aussi visibles dans
[la checklist](CHECKLIST_AVANCEMENT.md), le [README](README.md) et
[l'architecture détaillée](docs/architecture.md).

## Jalons : où est le code, à quoi sert-il ?

### V0 — Conception et documentation

**Où regarder**

- `README.md` : prérequis, architecture globale, ports, variables et démarrage.
- `docs/architecture.md` : flux de la saga, transactions et références
  interservices.
- `docs/diagrams/architecture-globale.svg` : schéma d'architecture.
- `docs/diagrams/classes-*.svg` : diagrammes de classes de chaque service.
- `CHECKLIST_AVANCEMENT.md` : suivi des livrables et des validations manquantes.

**Rôle et intérêt**

Définir les frontières des services et permettre de comprendre le système
avant de lire le code. Les bases sont séparées par service. Les identifiants
distants (`userId`, `projectionId`, `reservationId`, `paymentId`) ne sont pas
des relations JPA et ne créent pas de clés étrangères inter-bases.

### V1 — Modèle métier et CRUD

**Où regarder**

- `services/service-films/src/main/java/fr/cineresa/films/`
  (`api/`, `domain/`, `repository/`, `service/`, `web/`).
- `services/service-utilisateurs/src/main/java/fr/cineresa/utilisateurs/`
  (mêmes couches).
- `services/service-films/src/main/resources/application.yml` et
  `services/service-utilisateurs/src/main/resources/application.yml` :
  connexions aux bases distinctes.
- `postman/V1-crud.postman_collection.json` : scénarios préenregistrés.

**Rôle et intérêt**

Les contrôleurs exposent les API, les DTO valident les requêtes, les services
portent les règles métier et les repositories accèdent uniquement à la base
locale. L'utilisateur est désactivé logiquement plutôt que supprimé afin de
préserver l'historique.

**À présenter**

Créer puis consulter/modifier un film ou une séance, et créer puis désactiver
un utilisateur. La collection Postman existe; l'exécution réelle avec rapport
reste à faire.

### V2 — Eureka Service Discovery

**Où regarder**

- `infra/eureka-server/src/main/java/fr/cineresa/eureka/EurekaServerApplication.java`
- `infra/eureka-server/src/main/resources/application.yml`
- `config-repo/eureka-server.yml`
- Les fichiers `*Application.java` et `application.yml` des services métier :
  nom de service et configuration du client Eureka.

**Rôle et intérêt**

Chaque instance annonce son nom et son adresse à Eureka. Les autres
composants peuvent trouver un service par son nom logique plutôt que par une
adresse IP fixe; plusieurs instances peuvent porter le même nom.

**Preuve à montrer**

Ouvrir `http://localhost:8761`, puis vérifier que chaque service est présent
avec l'état `UP`. Cette preuve d'exécution n'a pas encore été enregistrée.

### V3 — API Gateway et Config Server

**Où regarder**

- `infra/api-gateway/src/main/java/fr/cineresa/gateway/ApiGatewayApplication.java`
- `infra/api-gateway/src/main/resources/application.yml`
- `infra/config-server/src/main/java/fr/cineresa/config/ConfigServerApplication.java`
- `infra/config-server/src/main/resources/application.yml`
- `config-repo/` : configurations portant le nom des applications.

**Rôle et intérêt**

La Gateway fournit un point d'entrée et route les chemins vers les services
via Eureka (`lb://...`). Le Config Server évite de dupliquer la configuration
et sert les fichiers externalisés aux applications.

**Preuve à montrer**

Consulter une configuration depuis `http://localhost:8888/service-films/default`,
puis appeler une route de service par la Gateway. Le chargement réel, le
routage et le load balancing doivent encore être démontrés avec Postman.

### V4 — Communication synchrone avec OpenFeign (`main`)

**Où regarder**

- [`ReservationService.java` sur main](https://github.com/youssefamargui/cinema/blob/main/services/service-reservations/src/main/java/fr/cineresa/reservations/service/ReservationService.java)
- Les clients `UserClient`, `ProjectionClient`, `InventoryClient` et
  `PaymentClient` dans
  `services/service-reservations/src/main/java/fr/cineresa/reservations/client/`.
- [`ReservationDtos.java` sur main](https://github.com/youssefamargui/cinema/blob/main/services/service-reservations/src/main/java/fr/cineresa/reservations/api/ReservationDtos.java)
- [`ReservationController.java` sur main](https://github.com/youssefamargui/cinema/blob/main/services/service-reservations/src/main/java/fr/cineresa/reservations/web/ReservationController.java)
  : endpoint `/reservations/{id}/details`.
- `services/service-films/src/main/java/fr/cineresa/films/service/ProjectionInventoryService.java`
  et `services/service-paiements/src/main/java/fr/cineresa/paiements/service/PaymentService.java`.
- [`V4-reservation.postman_collection.json` sur main](https://github.com/youssefamargui/cinema/blob/main/postman/V4-reservation.postman_collection.json)

**Rôle et intérêt**

Feign est utilisé lorsque l'appelant a besoin d'une réponse immédiate :
vérifier un utilisateur ou une séance, réserver les places, ou consulter des
données agrégées. Les DTO dédiés empêchent de partager directement les entités
JPA entre services.

**À présenter**

La collection V4 contient préparation, réservation réussie, détails enrichis,
utilisateur absent, stock insuffisant, paiement refusé et compensation. Elle
doit encore être exécutée sur les applications démarrées.

### V5 — Broker et notification RabbitMQ (`main`)

**Où regarder**

- `services/service-reservations/src/main/java/fr/cineresa/reservations/messaging/NotificationPublisher.java`
  : publication.
- `services/service-reservations/src/main/java/fr/cineresa/reservations/messaging/NotificationRabbitConfiguration.java`
  : échanges, files et routage.
- `services/service-notifications/src/main/java/fr/cineresa/notifications/service/NotificationMailService.java`
  : listeners RabbitMQ et envoi mail.
- `services/service-notifications/src/main/java/fr/cineresa/notifications/messaging/NotificationRabbitConfiguration.java`
- `docker-compose.yml` : broker et MailHog.

**Rôle et intérêt**

La réservation n'attend pas l'envoi du courriel. Le broker découple le service
métier du service de notification et permet un traitement asynchrone.

**Preuve à montrer**

Créer une réservation, observer le message consommé et ouvrir MailHog pour
montrer le courriel. Cette démonstration réelle reste à faire. En V7, RabbitMQ
est remplacé par Kafka.

### V6 — Résilience, erreurs et idempotence (`main`)

**Où regarder**

- `services/service-reservations/src/main/java/fr/cineresa/feignconfig/ReadOnlyFeignConfiguration.java`
  : retry des lectures Feign.
- `services/service-reservations/src/main/java/fr/cineresa/reservations/service/ReservationService.java`
  : circuit breaker autour des lectures utilisateur et séance.
- `config-repo/service-reservations.yml` et
  `services/service-reservations/src/main/resources/application.yml` :
  délais et paramètres Resilience4j.
- Les `ApiExceptionHandler.java` des services : réponses d'erreur cohérentes.
- Les entités et contrôleurs de réservation/paiement : clés
  `Idempotency-Key`, unicité et replay.
- [`V6-resilience-idempotency.postman_collection.json` sur main](https://github.com/youssefamargui/cinema/blob/main/postman/V6-resilience-idempotency.postman_collection.json)

**Rôle et intérêt**

Les timeouts limitent l'attente, le retry aide sur les erreurs transitoires
des lectures sans effets de bord, et le circuit breaker évite d'appeler en
boucle un service indisponible. Une clé d'idempotence rend un rejeu de
création sûr : même clé et même contenu renvoient le résultat existant;
contenu différent produit un conflit.

**À présenter**

La collection V6 contient les replays et les conflits d'idempotence; certains
scénarios de résilience demandent d'arrêter un service ou de répéter rapidement
les requêtes. Les essais réels restent à faire.

### V7 — Saga événementielle Kafka (`v7-kafka`)

**Où regarder**

- `shared/kafka-events/src/main/java/fr/cineresa/contracts/kafka/` :
  contrat `SagaEvent`, types/topics, codec et gestion Retry/DLT.
- `services/service-reservations/src/main/java/fr/cineresa/reservations/service/ReservationService.java`
  et `.../messaging/ReservationSagaConsumer.java` : coordinateur et transitions.
- `services/service-films/src/main/java/fr/cineresa/films/messaging/FilmSagaConsumer.java`
  et `.../service/ProjectionInventoryService.java` : réservation/libération des places.
- `services/service-paiements/src/main/java/fr/cineresa/paiements/messaging/PaymentSagaConsumer.java`
  : encaissement, annulation et remboursement.
- `services/service-notifications/src/main/java/fr/cineresa/notifications/messaging/NotificationKafkaConsumer.java`
  : consommation et email.
- Les répertoires `messaging/` de films, réservations et paiements :
  `OutboxEvent` et `OutboxPublisher`; les consommateurs enregistrent les
  `ProcessedEvent` dans leur base locale.
- `docker-compose.yml` : Kafka, bases, Redis et MailHog.
- `services/*/src/test/java/` : tests `FilmSagaTest`, `PaymentSagaTest`,
  `PaymentDeclineSagaTest`, `ReservationsSagaTest` et `NotificationSagaTest`.

**Rôle et intérêt**

`service-reservations` coordonne les étapes. Chaque service écrit dans sa
propre base et publie ses événements via une outbox. Les consommateurs
enregistrent les événements déjà traités; une répétition ne doit pas répéter
la transition métier. Les échecs persistants sont dirigés vers les topics
`.DLT`.

**À présenter**

Les tests automatisés couvrent confirmation/QR, places insuffisantes, refus
de paiement, annulation/remboursement, doublons et paiement tardif. La suite
complète a passé 17 tests. Le test bout en bout avec Kafka, PostgreSQL, Redis
et MailHog n'est pas encore démontré.

## Questions fréquentes des professeurs

### 1. Pourquoi une base par microservice ?

Chaque service est propriétaire de ses données et peut évoluer sans couplage
de schéma. Les autres services utilisent une API ou un événement; on ne crée
pas de clé étrangère entre bases.

### 2. Comment une réservation retrouve-t-elle l'utilisateur et la séance ?

Dans V4–V6, `service-reservations` utilise des clients Feign typés pour lire
les services correspondants. En V7, ces lectures restent synchrones, mais les
changements d'état interservices passent par Kafka.

### 3. Pourquoi séparer Entity, Repository, Service, Controller et DTO ?

Chaque couche a une responsabilité lisible : l'entité représente les données
locales, le repository les persiste, le service applique les règles, le
controller expose l'API et le DTO valide/limite les données échangées. On ne
renvoie donc pas directement les entités JPA comme contrat public.

### 4. Quelle différence entre Eureka, Gateway et Config Server ?

Eureka enregistre et découvre les instances; Gateway reçoit et route les
requêtes; Config Server distribue la configuration externalisée. Ils ont des
rôles complémentaires.

### 5. Pourquoi utiliser Feign pour certains appels et Kafka pour d'autres ?

Feign convient à une lecture qui doit répondre immédiatement à la requête.
Kafka convient à une commande ou une notification asynchrone où les services
doivent rester découplés. La saga accepte une cohérence éventuelle.

### 6. Comment éviter une réservation payée sans places ?

L'inventaire réserve les places de manière atomique avant la demande de
paiement. Si les places manquent, la saga annule la réservation sans encaisser.
Si le paiement échoue après réservation, l'événement de compensation libère
les places.

### 7. À quoi sert la compensation d'une saga ?

Il n'y a pas de transaction distribuée englobant plusieurs bases. Chaque
service valide sa transaction locale; si une étape échoue, un événement
inverse l'effet déjà réalisé, par exemple libérer les places ou rembourser un
paiement encaissé.

### 8. Quelle différence entre `Idempotency-Key` et `eventId` ?

`Idempotency-Key` identifie une demande HTTP client rejouée. `eventId` identifie
un message Kafka, afin que le consommateur ignore un événement déjà traité.
Les deux protègent des doublons à des niveaux différents.

### 9. Pourquoi l'outbox est-elle nécessaire ?

Sans outbox, un service peut valider sa base puis tomber avant la publication
Kafka. L'outbox enregistre l'événement dans la même transaction métier; un
relais le publie ensuite. Comme un doublon de publication reste possible, le
consommateur déduplique par `eventId`.

### 10. Que se passe-t-il après plusieurs erreurs Kafka ?

Le consommateur réessaie avec un backoff configuré. Après les tentatives
prévues, l'événement est publié dans le topic source suffixé `.DLT` afin
d'isoler l'erreur et permettre une analyse/reprise.

### 11. Les emails sont-ils exactement-once ?

Non. La base et le serveur SMTP ne partagent pas de transaction. Un arrêt
après l'envoi mais avant l'enregistrement de l'événement peut entraîner un
renvoi. La déduplication protège le traitement Kafka, mais ne garantit pas
l'exactly-once externe.

### 12. Pourquoi les tests Postman sont-ils demandés en plus des tests Maven ?

Postman conserve des requêtes reproductibles contre les API réellement
démarrées et permet d'observer les réponses HTTP et les échanges entre
services. Les tests Maven automatisent les règles locales, souvent avec H2 ou
des mocks; ils ne remplacent ni le rapport Postman ni les preuves d'exécution.

### 13. Pourquoi ne pas réessayer automatiquement tous les appels Feign ?

Un retry est approprié aux lectures sans effet de bord (par exemple utilisateur
ou séance). Réessayer une création ou un paiement sans mécanisme d'idempotence
peut produire un doublon; ces opérations doivent utiliser une clé stable ou
une compensation adaptée.

### 14. Les tests prouvent-ils le fonctionnement de tout le système ?

Les tests Maven vérifient les règles des services et les transitions avec H2
et des doubles pour les dépendances. Ils ne prouvent pas à eux seuls le
fonctionnement live d'Eureka, du broker, des bases PostgreSQL ou de MailHog.
Il faut compléter par les scénarios Postman et les preuves de démarrage.

### 15. Pourquoi V7 ne contient-il pas le code V4–V6 ?

Le travail V7 devait repartir de V3. Les sources V4–V6 restent donc sur
`main`; `v7-kafka` reprend la base V3 et implémente la variante saga Kafka.
Pour comparer les architectures, on présente la version synchrone sur `main`
puis la version événementielle sur `v7-kafka`.

## Statut de validation à annoncer honnêtement

- La compilation, le packaging et les 17 tests Maven de `v7-kafka` sont passés.
- La configuration YAML Compose a été validée.
- Le démon Docker répond actuellement, mais aucun conteneur Ciné-Résa n'est
  démarré; les tests réels avec les services restent à effectuer.
- Les exécutions Postman V1, V4 et V6 doivent encore être faites et leurs
  rapports conservés; les preuves runtime Eureka/Config Server/Gateway et
  RabbitMQ/Kafka/MailHog restent à produire.
