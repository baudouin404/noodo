# NOODO

Plateforme PWA financière pour commerçantes du Burkina Faso (Java 21, Spring Boot 3.3, PostgreSQL 16, Angular 18).
La seule source de vérité fonctionnelle et technique est le dossier `Docs/`.

## Prérequis
- **Java 21** (`JAVA_HOME` pointant sur un JDK 21)
- **Docker** et **Docker Compose** (utilisateur membre du groupe `docker`)
- **Port `5436` disponible** (port hôte du conteneur `db`, choisi pour éviter le conflit avec un PostgreSQL local sur `5432`)
- **Node.js 22** et **npm** (pour le client `noodo-web`)

## Persistance de la base de données

Les données PostgreSQL sont stockées dans le volume Docker nommé **`noodo_dbdata`** (déclaré explicitement dans `docker-compose.yml`, donc indépendant du nom du dossier du projet). Elles survivent à l'arrêt de Docker, au redémarrage du PC, à `docker compose restart db`, à `docker compose up -d --force-recreate db` et à `docker compose down` (sans `-v`). Le conteneur `db` redémarre automatiquement avec Docker Desktop (`restart: unless-stopped`).

- Pour inspecter la vraie base avec pgAdmin/DBeaver : hôte `localhost`, port **`5436`**, base `noodo`, utilisateur `noodo_owner` / mot de passe `dev` (les PostgreSQL natifs Windows sur `5432`/`5434` sont ignorés par l'application).
- **Ne jamais lancer `docker compose down -v`**, `docker volume rm noodo_dbdata` ni « Purge data » de Docker Desktop : cela supprime définitivement le volume et les données. En cas de doute, faire une sauvegarde avant :

```powershell
docker exec code_2-db-1 pg_dump -U noodo_owner -Fc -f /tmp/noodo.dump noodo
docker cp code_2-db-1:/tmp/noodo.dump .\noodo-backup.dump
```

## Démarrer l'application en développement

Utilisez Java 21, Node.js 22, npm et Docker Compose. Les commandes ci-dessous sont lancées depuis la racine du projet. Démarrez PostgreSQL une seule fois, puis gardez les deux commandes de serveur en cours dans deux terminaux distincts.

```bash
# 1. Démarrer PostgreSQL 16 et initialiser les rôles
docker compose up -d db

# 2. Terminal API — Flyway initialise la base au premier démarrage
cd noodo-api
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"

# 3. Terminal frontend
cd noodo-web
npm ci
npm start
```

Le frontend est accessible sur `http://localhost:4200` et transmet `/api` à l'API locale sur `http://localhost:8088`. L'inscription et la connexion ouvrent ensuite le tableau de bord; les opérations, les clients/fournisseurs, les factures avec règlements, les budgets Premium avec alertes, les objectifs d’épargne et les rapports sont accessibles depuis la navigation. Le profil et le compte sont accessibles depuis l’accueil. La propriétaire peut gérer les réglages du compte et créer ou désactiver jusqu’à cinq accès employés avec Premium. Les opérations distinguent Activité et Foyer; les résumés journaliers/mensuels et le rapport du soir du foyer sont gratuits, tandis que les analyses détaillées et le bilan mensuel du foyer nécessitent Premium. Les Nœuds sont des enveloppes de suivi : ils ne déclenchent aucun transfert de fonds et leurs versements ne modifient pas le résultat de trésorerie. Les ventes et dépenses peuvent être enregistrées hors ligne dans un stockage local chiffré, puis envoyées par lots idempotents; les conflits affichent les deux versions et demandent un choix. La console d’administration à `http://localhost:4200/admin/connexion` exige mot de passe et TOTP; elle gère les comptes, les paramètres versionnés, les référentiels, les journaux, les demandes de données et les validations Premium. Les pièces jointes et certains modules du cahier restent à implémenter.

Le premier superadministrateur est créé une seule fois au démarrage de l’API si aucun compte ADMIN/SUPPORT n’existe. Compose lit facultativement `pass.txt` (téléphone et mot de passe temporaire) et `mfa-setup.txt` (graine TOTP et clé de chiffrement MFA); ces fichiers locaux sont ignorés par Git et doivent rester en permissions `600`. Après l’enrôlement TOTP, retirez uniquement la graine TOTP de `mfa-setup.txt` et conservez la clé MFA stable pour les redémarrages. La première connexion impose le remplacement du mot de passe temporaire; supprimez ensuite `pass.txt`. Pour lancer l’API directement avec Maven, exportez les mêmes variables d’environnement avant de démarrer.

Pour démarrer les trois services dans des conteneurs plutôt que les serveurs de développement :

```bash
docker compose up --build
```

### Vérifications et tests
- Santé (`readiness`) : `http://localhost:8088/actuator/health/readiness` (`{"status":"UP"}`)
- OpenAPI / Swagger UI (profil `dev`) : `http://localhost:8088/api/v1/openapi.json` et `http://localhost:8088/swagger-ui.html`
- Test de fumée : `./ops/smoke.sh http://localhost:8088`
- Tests frontend : `(cd noodo-web && npm test -- --runInBand)`
- Tests backend unitaires : `(cd noodo-api && ./mvnw test)`
- Suite backend complète (incluant Testcontainers) : `(cd noodo-api && ./mvnw -U clean verify)`
