# Ciné-Résa — base V3

Base reconstruite des jalons V0 à V3 du projet de réservation de cinéma.
Elle comprend le CRUD films/séances et utilisateurs, Eureka, le Config Server
et l'API Gateway. Les services de réservation, de paiement et de notification
seront ajoutés par les jalons suivants.

## Prérequis

- JDK 21 ou supérieur compatible avec Spring Boot 3
- Docker Compose v2

Maven est téléchargé automatiquement par le Wrapper. Sous Windows, vérifier
que `JAVA_HOME` pointe vers le JDK installé.

## Démarrer les bases

Depuis la racine du dépôt :

```powershell
$env:FILMS_DB_PASSWORD = Read-Host "Mot de passe de la base films"
$env:USERS_DB_PASSWORD = Read-Host "Mot de passe de la base utilisateurs"
docker compose up -d db-films db-utilisateurs
```

Les bases sont exposées sur `localhost:5433` (films) et `localhost:5434`
(utilisateurs). Les mots de passe ne sont pas stockés dans le dépôt.

## Ordre de démarrage

Ouvrir un terminal par composant, depuis la racine :

```powershell
.\mvnw.cmd -pl infra/config-server spring-boot:run
.\mvnw.cmd -pl infra/eureka-server spring-boot:run
.\mvnw.cmd -pl infra/api-gateway spring-boot:run
```

Puis démarrer les services métier :

```powershell
$env:FILMS_DB_PASSWORD = Read-Host "Mot de passe de la base films"
.\mvnw.cmd -pl services/service-films spring-boot:run
```

```powershell
$env:USERS_DB_PASSWORD = Read-Host "Mot de passe de la base utilisateurs"
.\mvnw.cmd -pl services/service-utilisateurs spring-boot:run
```

Le Config Server lit les fichiers de `config-repo/`. Les services utilisent
Eureka pour la découverte et la Gateway route les requêtes vers les instances
disponibles.

| Composant | URL |
|---|---|
| Eureka | http://localhost:8761 |
| Config Server | http://localhost:8888 |
| API Gateway | http://localhost:8080 |
| Health Gateway | http://localhost:8080/actuator/health |

Routes Gateway :

- `/api/service-films/movies`
- `/api/service-films/projections`
- `/api/service-utilisateurs/users`

## Compiler et tester

```powershell
.\mvnw.cmd test
```

Les tests utilisent H2 et ne requièrent pas PostgreSQL.

## Historique de cette base

Le dépôt ne contenait pas de tag V3 : son commit initial regroupait déjà les
jalons V0 à V5. Cette base V3 a donc été reconstruite pour fournir le point de
départ de la branche `v7-kafka`, conformément au cahier des charges.
