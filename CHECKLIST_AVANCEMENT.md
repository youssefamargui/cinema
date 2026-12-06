# Ciné-Résa — avancement par jalon

Branche de travail : `v7-kafka`. Le jalon V7 repart d'une base V3
reconstruite, car le dépôt ne contenait pas de tag V3 historique. Les jalons
V4 à V6 ont été réalisés et poussés sur `main`, mais leurs anciennes
implémentations ne sont pas fusionnées dans cette branche : V7 remplace
l'orchestration synchrone par une saga Kafka.

## V0 — Conception

- [x] Architecture microservices et modèle métier documentés.
- [x] Maven multi-module, Wrapper et consignes de lancement.
- [ ] Refaire une installation complète sur une machine propre.

## V1 — CRUD

- [x] CRUD films, séances et utilisateurs, validation des DTO et PostgreSQL
  séparé par service.
- [x] Collection Postman V1 et tests automatisés H2.
- [ ] Rejouer les scénarios Postman sur les services démarrés avec PostgreSQL.

## V2 — Eureka

- [x] Serveur Eureka et clients de découverte configurés.
- [ ] Démarrer l'ensemble et conserver une preuve des instances `UP`.

## V3 — Config Server et Gateway

- [x] Configuration externalisée dans `config-repo/`.
- [x] Gateway configurée avec routage `lb://` via Eureka.
- [ ] Vérifier en direct la configuration distante et le load balancing avec
  plusieurs instances.

## V4 — Réservations et paiements synchrones

- [x] Inventaire atomique des places, réservation, paiement, QR code et
  compensation implémentés sur `main`.
- [x] Tests automatisés des parcours principaux passés avant la reconstruction
  de la base V3.
- [ ] Rejouer les scénarios V4 bout en bout sur cette branche (les services V4
  ne sont pas inclus dans la base V3 de `v7-kafka`).

## V5 — Notifications RabbitMQ

- [x] Notifications asynchrones RabbitMQ/MailHog implémentées sur `main`.
- [x] Tests de service passés avant la reconstruction de la base V3.
- [ ] Non applicable à l'architecture V7 : RabbitMQ est remplacé par Kafka.

## V6 — Résilience

- [x] Résilience, clés d'idempotence et limitation de débit Redis implémentées
  et poussées sur `main`.
- [x] La limitation de débit Redis du Gateway est conservée dans cette branche.
- [ ] Revalider en direct Redis et les scénarios V6 sur cette branche.

## V7 — Saga événementielle Kafka

- [x] Base V3 reconstruite et taguée `V3`; branche `v7-kafka` créée depuis
  cette base.
- [x] Contrat d'événement commun et topics Kafka `cineresa.*`.
- [x] Coordinateur de saga dans `service-reservations`; lectures utilisateur
  et séance synchrones, écritures interservices événementielles.
- [x] Outbox transactionnelle et publication après persistance locale dans
  films, réservations et paiements.
- [x] Déduplication `processed_events` dans les transactions consommatrices.
- [x] Inventaire local films avec allocations idempotentes, libération et
  tombstones d'annulation.
- [x] Paiements idempotents, remboursement des paiements encaissés et
  protection contre les demandes de paiement tardives.
- [x] Notifications Kafka et configuration MailHog.
- [x] Retry avec backoff puis routage vers les topics `.DLT`.
- [x] Redis conservé pour le rate limiting de la Gateway.
- [x] Tests couvrant confirmation/QR, places insuffisantes, paiement refusé,
  annulation et remboursement, doublons et paiement tardif.
- [x] Suite Maven complète et packaging réussis : 17 tests, zéro échec.
- [x] `docker compose config --quiet` valide avec des variables de test
  temporaires.
- [ ] Démarrer Kafka, Redis, PostgreSQL et MailHog puis démarrer les services.
- [ ] Tester les sept scénarios V7 bout en bout avec de vrais services et
  conserver les preuves (réservation, état, mails, compensation et DLT).
- [ ] Vérifier le traitement réel des messages en `.DLT` et la récupération
  après redémarrage.
- [x] README, architecture et checklist mis à jour.
- [x] Branche `v7-kafka` poussée sur `origin`; commit `72394af`.
- [x] Tag reconstruit `V3` poussé sur `origin`.
- [ ] Relancer l'infrastructure une fois le démon Docker disponible, puis faire
  les vérifications bout en bout.

## Variables Compose

Compose requiert les variables `FILMS_DB_PASSWORD`, `USERS_DB_PASSWORD`,
`RESERVATIONS_DB_PASSWORD`, `PAYMENTS_DB_PASSWORD`,
`NOTIFICATIONS_DB_PASSWORD` et `REDIS_PASSWORD`. Elles ne sont pas stockées
dans le dépôt. Le refus simulé d'un paiement se règle avec
`PAYMENT_FORCE_DECLINE=true` pour le processus de `service-paiements`.
