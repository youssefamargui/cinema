# Ciné-Résa — checklist, base V3

Cette branche représente le point de départ V3 reconstruit du jalon V7. Le
dépôt ne possédait pas de tag V3 : le commit initial contenait déjà les
implémentations V0 à V5.

## V0 — Conception

- [x] Architecture microservices et modèle initial documentés.
- [x] Maven Wrapper et instructions de lancement ajoutés.
- [ ] Valider le démarrage du projet sur une machine propre.

## V1 — CRUD

- [x] CRUD films et séances.
- [x] CRUD et désactivation des utilisateurs.
- [x] DTO validés et bases PostgreSQL séparées.
- [x] Collection Postman V1 et tests Maven/H2.
- [ ] Exécuter les scénarios Postman sur les services avec PostgreSQL.

## V2 — Eureka

- [x] Serveur Eureka et clients configurés.
- [ ] Vérifier toutes les instances `UP` et conserver une preuve.

## V3 — Config Server et Gateway

- [x] Config Server et fichiers externalisés dans `config-repo/`.
- [x] Gateway configurée avec routage `lb://` via Eureka.
- [ ] Vérifier en direct l'application de la configuration distante.
- [ ] Tester routage et load balancing avec deux instances.

## Jalons ultérieurs

V4–V7 ne font pas partie de cette base ; V7 sera développé sur la branche
`v7-kafka`.
