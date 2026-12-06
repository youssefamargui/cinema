# Ciné-Résa — checklist d'avancement

## Base de l'évaluation

Checklist établie à partir de `Cahier des charges — Ciné-Résa.pdf` et mise à
jour après création du premier socle de code. Les cases distinguent les
implémentations ajoutées des validations encore attendues :

- **Défini dans le PDF** signifie que le besoin ou la conception est décrit,
  pas que la fonctionnalité est implémentée.
- **Implémenté** signifie que le code ou le livrable correspondant existe.
- Les tests Maven des jalons V1, V4 et V5 passent avec H2 ; les validations
  multi-services via Docker/Postman et les preuves demandées restent à faire.

## Vue d'ensemble

| Jalon | Sujet | État d'après les éléments fournis |
|---|---|---|
| V0 | Conception et documentation | Partiel : architecture et modèle documentés ; validation complète du README à faire |
| V1 | Modèle de données et CRUD | Implémenté ; tests API Maven/H2 réussis ; Postman à exécuter |
| V2 | Eureka / Service Discovery | Implémenté ; enregistrement réel et capture à vérifier |
| V3 | Config Server et API Gateway | Implémenté ; chargement distant et routage réel à vérifier |
| V4 | Réservations, paiements et OpenFeign | Implémenté ; tests API/H2 réussis ; démonstration multi-services à faire |
| V5 | RabbitMQ et notifications | Implémenté ; démonstration réelle avec MailHog à faire |
| V6 | Résilience, erreurs et idempotence | Implémenté ; tests ciblés Maven réussis ; démonstration distribuée à faire |
| V7 | Saga événementielle Kafka | Conception spécifiée ; branche et implémentation à vérifier |

## V0 — Conception et documentation

**Déjà décrit dans le PDF**

- [x] Périmètre, acteurs, règles de gestion et cycle de vie d'une réservation.
- [x] Architecture cible : quatre services métier initiaux, service de
  notifications, infrastructure, bases séparées et brokers.
- [x] Modèle de données et références interservices prévues par identifiant.
- [x] Parcours de réservation synchrone et flux événementiels décrits.

**Livrables et validations**

- [x] Schéma d'architecture et modèle initial documentés dans
  [`docs/architecture.md`](docs/architecture.md).
- [x] Diagramme des entités livrées en V1, avec la relation locale
  `Movie`–`Projection`.
- [x] Diagrammes des entités réservation et paiement, distinguant
  les références distantes des relations locales.
- [x] README avec prérequis, ports, lancement, routes et exemples d'API.
- [x] Maven Wrapper ajouté pour éviter une installation Maven préalable.
- [ ] Vérifier qu'une personne tierce peut lancer le projet en suivant seulement
  le README et les commandes Docker.

## V1 — Modèle de données et CRUD

- [x] `service-films` : CRUD des films et des séances.
- [x] `service-utilisateurs` : création, lecture, modification et désactivation
  des utilisateurs.
- [x] Architecture en couches Entity → Repository → Service → Controller.
- [x] DTO validés et mappés ; les entités ne sont pas exposées par l'API.
- [x] Une base PostgreSQL dédiée par service, sans accès croisé.
- [x] Collection Postman V1 avec scénarios CRUD et erreurs.
- [x] Tests API Maven/H2 réussis pour la validation, les ressources absentes,
  les conflits d'email, la désactivation et la suppression d'un film lié.
- [ ] Exécuter tous les scénarios Postman sur les services démarrés avec
  PostgreSQL.

## V2 — Service Discovery (Eureka)

- [x] Serveur Eureka configuré (port 8761).
- [x] Clients Eureka configurés pour les services métier.
- [ ] Vérifier que les instances apparaissent `UP` dans le tableau de bord.
- [ ] Conserver une capture ou autre preuve de validation.

## V3 — Config Server et API Gateway

- [x] Config Server configuré (port 8888) avec fichiers externalisés dans
  `config-repo/`.
- [x] Clients configurés pour récupérer leur configuration distante.
- [x] API Gateway configurée (port 8080) avec routage `lb://` via Eureka.
- [ ] Tester les requêtes à travers la Gateway.
- [ ] Vérifier le routage et le load balancing avec deux instances d'un même service.
- [x] Vérifier que le Config Server sert bien la configuration métier depuis
  `config-repo/`.
- [ ] Confirmer au démarrage d'un service que les valeurs distantes sont
  effectivement appliquées.
- [ ] Documenter les ports, routes et procédure de démarrage.

## V4 — Réservations et paiements synchrones (OpenFeign)

- [x] Clients OpenFeign typés avec DTO dédiés pour les services concernés.
- [x] Vérifier l'existence et l'état actif de l'utilisateur avant toute réservation.
- [x] Vérifier la séance et réserver atomiquement les places avant l'encaissement.
- [x] Calculer le montant côté serveur : tarif unitaire × nombre de places.
- [x] Enregistrer la réservation en attente, encaisser, puis confirmer et générer
  un QR code unique après succès du paiement.
- [x] Ajouter la consultation d'une réservation enrichie par agrégation Feign.
- [x] En cas d'échec, libérer les places et rembourser tout encaissement effectué.
- [x] Collection Postman V4 : succès, utilisateur inconnu, places insuffisantes,
  paiement refusé et annulation/remboursement.
- [x] Tests API/H2 : parcours nominal, référence utilisateur, places atomiques,
  paiement refusé, remboursement et consultation enrichie.
- [ ] Tester le parcours complet avec les quatre services démarrés et vérifier
  les états finaux sur PostgreSQL.
- [ ] Tester l'indisponibilité des services distants et la récupération après
  une réponse de paiement perdue.

## V5 — Notifications asynchrones (RabbitMQ)

- [x] Configurer RabbitMQ, exchange, files durables, retry et dead-letter queue.
- [x] Publier les événements de confirmation, annulation et remboursement après
  validation de l'opération métier.
- [x] Implémenter les publishers et le service consommateur de notifications.
- [x] Configurer l'envoi SMTP local via MailHog et les courriels de confirmation,
  annulation et remboursement.
- [x] Tester les courriels générés et la publication des événements depuis les
  parcours de réservation avec des dépendances simulées.
- [ ] Démontrer le parcours complet jusqu'à la réception du mail.
- [x] Rendre les files durables pour que l'indisponibilité du consommateur
  n'empêche pas la publication des notifications.
- [ ] Vérifier en conditions réelles qu'une réservation aboutit consommateur
  arrêté, puis que les messages sont reçus à son redémarrage.

## V6 — Résilience, gestion d'erreurs et idempotence

- [x] Circuit Breaker Resilience4j avec fallback sur les lectures Feign
  utilisateur et séance ; les erreurs distantes sont renvoyées en `503`.
- [x] Timeouts (2 s connexion, 3 s lecture) et retry limité avec backoff pour
  les appels de lecture ; les appels avec effets de bord ne sont pas réessayés.
- [x] Gestion des erreurs avec format cohérent et réponses explicites,
  notamment `404`, `409` et `503`.
- [x] Idempotence des créations de réservation et de paiement via
  `Idempotency-Key` : un rejeu retourne le même résultat sans nouvel effet.
- [x] Rate Limiting global sur la Gateway via Redis, par adresse IP
  (10 requêtes/s, burst 20).
- [x] Tests Maven/H2 ciblés des API de réservation et de paiement réussis,
  incluant les clés manquantes, rejouées et réutilisées avec un autre contenu.
- [x] Collection Postman V6 ajoutée avec rejouage de réservation/paiement et
  conflit de contenu.
- [ ] Tester en conditions réelles les pannes, délais dépassés, compensations,
  ouverture du circuit et limitation de débit via Postman.
- [ ] Vérifier que les erreurs sont explicites et qu'aucun stock ou paiement
  n'est laissé dans un état incohérent lors des scénarios distribués.

## V7 — Saga événementielle Kafka

- [ ] Créer la branche `v7-kafka` à partir de V3, comme demandé.
- [ ] Implémenter les topics et la saga de réservation, paiement, annulation
  et remboursement.
- [ ] Garantir l'idempotence des consommateurs et des opérations métier.
- [ ] Enregistrer les événements traités dans la même transaction locale ;
  publier après commit ou utiliser un outbox.
- [ ] Traiter retry, backoff et dead-letter topic.
- [ ] Reprendre les notifications avec Kafka et le Rate Limiting de la Gateway.
- [ ] Tester les sept scénarios V7 décrits dans le PDF, notamment paiement
  tardif, message dupliqué et annulation de séance.
- [ ] Fournir les preuves de tests et de démonstration.

## Livraison et points à clarifier

- [x] Fournir les collections Postman V1 et V4.
- [x] Fournir la collection Postman V6.
- [x] Ajouter des tests d'intégration des API et compensations V4 avec clients
  Feign simulés et H2.
- [ ] Vérifier le démarrage reproductible de tous les services et brokers avec
  Docker Compose, les health checks et les dépendances.
- [x] Aucun mot de passe réel de base ou RabbitMQ n'est codé dans le dépôt ;
  les services les reçoivent par variables d'environnement.
- [ ] Syntaxe Docker Compose avec Redis à valider ; démarrage réel des
  conteneurs à vérifier.
- [ ] Produire les preuves demandées : captures Eureka, tests Gateway, mails,
  scénarios Postman et tests de résilience.
- [ ] Confirmer avec l'enseignant le barème V5/V6 : le PDF indique que la grille
  est ramenée à 10 éléments en regroupant deux lignes V5 et V6, et recommande
  de faire confirmer ce découpage.

## Prochaine étape

Exécuter la démonstration intégrée V6 avec PostgreSQL, RabbitMQ, Redis et les
services lancés ; conserver les preuves demandées. V7 (saga Kafka) reste ensuite
à réaliser.
