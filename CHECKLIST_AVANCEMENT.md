# Ciné-Résa — suivi selon les livrables V0 à V7

Cette checklist suit les critères détaillés du cahier des charges. Une case
cochée signifie que le code ou le livrable existe; les vérifications réelles
avec Postman et les services démarrés sont séparées.

Pour préparer la soutenance, consulter aussi le [guide des jalons et questions
fréquentes](how.md).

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

![Schéma global des services Ciné-Résa](./docs/diagrams/architecture-globale.svg)

### Diagrammes de classes par microservice

Chaque panneau montre les classes et données principales du service. Les
champs `userId`, `projectionId`, `paymentId` ou `reservationId` signalés
« distant » sont des identifiants échangés par API/événement; seuls les liens
JPA explicitement indiqués restent dans une même base.

#### `service-films`

![Diagramme de classes du service films](./docs/diagrams/classes-films.svg)

#### `service-utilisateurs`

![Diagramme de classes du service utilisateurs](./docs/diagrams/classes-utilisateurs.svg)

#### `service-reservations`

![Diagramme de classes du service reservations](./docs/diagrams/classes-reservations.svg)

#### `service-paiements`

![Diagramme de classes du service paiements](./docs/diagrams/classes-paiements.svg)

#### `service-notifications`

![Diagramme de classes du service notifications](./docs/diagrams/classes-notifications.svg)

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
- [x] Collection Postman V4 pré-enregistrée sur `main` :
  `postman/V4-reservation.postman_collection.json`.
- [ ] Exécuter les scénarios d'agrégation et de cohérence interservices et
  conserver le rapport Postman.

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
- [x] Collection Postman V6 pré-enregistrée sur `main` :
  `postman/V6-resilience-idempotency.postman_collection.json`.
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

La configuration Compose est valide et le démon Docker répond maintenant.
Aucun conteneur Ciné-Résa n'est actuellement lancé (`docker compose ps --all`
est vide). Les validations qui exigent des services démarrés restent donc à
effectuer.
