# AUDIT TECHNIQUE — NOODO (Phase 1)

> Date : 23 décembre 2026  
> Référence unique : `Docs/NOODO - Dossier technique.pdf`, `Docs/V1__init.sql`, `Docs/NOODO - Diagrammes UML.pdf`, `Docs/NOODO_maquettes_64_ecrans/shots/`  
> État audité : commit `775ac16` (`fix(boot): démarrage reproductible`)

## 1. Synthèse exécutive

| Axe | Constat | Gravité |
|---|---|---|
| **P1 — Démarrage** | **Résolu en Phase 0** : `docker compose up -d db`, `./mvnw -U clean verify` (4 unitaires + 9 IT Testcontainers verts), API `readiness=UP`, Swagger/OpenAPI `200` en `dev`, `ops/smoke.sh` = `Smoke OK`. | Résolu |
| **P2 — Exploitation de Spring** | `JdbcTemplate` direct dans 3 services transverses, `@ConfigurationProperties` non validées, `AuthService` incomplet (`AUTH-02`), 13 modules métier absents, pas d'événements Spring ni `@Cacheable` ni jobs `@Scheduled`. | Bloquante |
| **P3 — Exceptions et tests** | Pas de hiérarchie `NoodoException`, handlers incomplets (`405`/`409` optimiste/`400` header), 0 `@WebMvcTest`, 0 test de contrat OpenAPI, pas de JaCoCo ni PIT, RLS testée sur 13/25 tables. | Bloquante |
| **P4 — Qualité du code** | Pas de Spotless/Checkstyle/SpotBugs dans `pom.xml`, 3 `catch (Exception)` larges, 2 méthodes > 30 lignes, 1 duplication d'écriture JSON d'erreur HTTP, 1 branche redondante TS. | Haute |
| **P5 — Frontend navigable** | 1 seule route placeholder (`SocleAccueilComponent`), 0/64 écrans (`54 S` + `10 A`), pas de `tab-bar`/`fab`/page `404`/`Docs/NAVIGATION.md`, 84 vulnérabilités `npm audit` sur Angular 18. | Bloquante |
| **P6 — Connexion front/back** | Pas d'`environment.ts`, pas de génération OpenAPI → TS, `sync-engine.ts` absent, aucun parcours connecté au backend, 0 E2E bout-en-bout contre Docker Compose. | Bloquante |

> **Écart documentaire constaté** : le dossier (`6.2`) et `Docs/NOODO_maquettes_64_ecrans/shots/` contiennent **54 écrans utilisatrice** (`S01..S25`, `S27..S55` — **`S26` n'existe pas**) et **10 écrans admin** (`A01..A10`), soit **64 écrans** au total (et non 65).

---

## 2. Défauts détaillés (P2 à P6)

### P2 — Exploitation de Spring et architecture serveur

| # | Fichier (lignes) | Règle / bonne pratique violée | Gravité | Correctif prévu (Phase 2) |
|---|---|---|---|---|
| P2-1 | `noodo-api/src/main/java/bf/noodo/commun/offre/OffreGuard.java` (22–65) | Accès `JdbcTemplate` direct sans `@Transactional(readOnly = true)`, sans dépôt Spring Data ni `@Cacheable` pour `droit_offre` | Haute | Passer par dépôts JPA/Spring Data + `@Cacheable` sur les règles plateforme |
| P2-2 | `noodo-api/src/main/java/bf/noodo/commun/audit/AuditService.java` (26–57) | Écritures d'audit couplées synchronement via `JdbcTemplate` au lieu d'événements Spring (`ApplicationEventPublisher` + `@TransactionalEventListener`) | Moyenne | Introduire événements de domaine audit/outbox + dépôt JPA `journal_audit`/`journal_securite` |
| P2-3 | `noodo-api/src/main/java/bf/noodo/commun/idempotence/IdempotenceService.java` (35–67) | SQL brut via `JdbcTemplate` ; `IdempotencyFilter` (prévu en `6.4`) absent | Haute | Créer `CleIdempotenceRepository` + `IdempotencyFilter` (`ALG-15`) |
| P2-4 | `noodo-api/src/main/java/bf/noodo/commun/securite/NoodoProperties.java` (7–35) | `@ConfigurationProperties` sans `@Validated` ni contraintes Bean Validation | Haute | Ajouter `@Validated`, `@NotBlank`, `@NotNull`, `@Positive` |
| P2-5 | `noodo-api/src/main/java/bf/noodo/commun/securite/SecurityConfig.java` (44–102) | Filtres instanciés par `new` ; `UserDetailsServiceAutoConfiguration` non exclue (génère un mot de passe mémoire au démarrage) | Moyenne | Exclure `UserDetailsServiceAutoConfiguration`, extraire les helpers de sécurité |
| P2-6 | `noodo-api/src/main/java/bf/noodo/auth/service/AuthService.java` (54–86) | `AUTH-02` non conforme : pas de cookie `noodo_refresh` (`D-08`), pas de ligne `jeton_rafraichissement`, pas de contrôle de `compte.statut` (`COMPTE_SUSPENDU`) | Bloquante | Implémenter `AUTH-01..09` complets (`jeton_rafraichissement`, rotation, famille, `compte.statut`) |
| P2-7 | `noodo-api/src/main/java/bf/noodo/auth/service/AuthService.java` (27–28) | `ECHECS_MAX = 5` et `BLOCAGE_MINUTES = 10` codés en dur au lieu de `reglage`/propriétés | Moyenne | Lire depuis `NoodoProperties` / service `reglage` caché |
| P2-8 | `noodo-api/src/main/java/bf/noodo/auth/api/ConnexionCmd.java` (5–8) | Validation basique `@NotBlank` sans contraintes composées (`@TelephoneBf`, `@MontantFcfa`, `@UuidV7`) | Moyenne | Créer les annotations Bean Validation personnalisées |
| P2-9 | `noodo-api/src/main/resources/application.yml` (39–43) | OpenAPI minimaliste (`"OpenAPI definition"`, `"v0"`), sans `SecurityScheme` Bearer JWT ni métadonnées | Haute | Configurer `OpenApiConfig` aligné sur la partie 8 |
| P2-10 | `noodo-api/src/main/java/bf/noodo/` | 13 modules métier absents (`compte`, `referentiel`, `journal`, `tiers`, `facturation`, `budget`, `epargne`, `rapport`, `synchro`, `notification`, `admin`, `paiement`) ; pas de `@Scheduled` + `pg_try_advisory_lock` | Bloquante | Implémenter les modules prioritaires (auth, compte, referentiel, journal, synchro, etc.) |
| P2-11 | `noodo-api/src/main/resources/` | `application-recette.yml` absent (`10.1`) | Basse | Ajouter `application-recette.yml` |

### P3 — Exceptions et tests

| # | Fichier (lignes) | Règle / bonne pratique violée | Gravité | Correctif prévu (Phase 2) |
|---|---|---|---|---|
| P3-1 | `noodo-api/src/main/java/bf/noodo/commun/erreur/ApiException.java` (1–50) | Pas de hiérarchie `NoodoException` (`RegleMetierException`, `PremiumRequisException`, `IntrouvableException`, `ConflitException`, `NonAuthentifieException`) | Haute | Introduire la hiérarchie `NoodoException` |
| P3-2 | `noodo-api/src/main/java/bf/noodo/commun/erreur/ApiExceptionHandler.java` (1–146) | Gestionnaires manquants : `OptimisticLockingFailureException` (`409`), `HttpRequestMethodNotSupportedException` (`405`), `MissingRequestHeaderException` (`400`), `AuthenticationException` (`401`) | Haute | Compléter `@RestControllerAdvice` et tester chaque cas |
| P3-3 | `noodo-api/src/test/java/` | Aucun test `@WebMvcTest` sur les contrôleurs ; aucun test unitaire sur `AuthService`, `JwtService`, `RateLimitFilter`, `AuditService`, `OffreGuard`, `IdempotenceService` | Bloquante | Ajouter tests unitaires Mockito/AssertJ + `@WebMvcTest` |
| P3-4 | `noodo-api/src/test/java/bf/noodo/rls/DatabaseRlsAndTriggersIT.java` (66–70) | 12 tables RLS + `unite` vérifiées sur les 25 tables protégées par RLS dans `V1__init.sql` ; pas de test de concurrence `reglement` simultané ni d'idempotence `operation` | Haute | Couvrir les 25 tables RLS + concurrence `FOR UPDATE` |
| P3-5 | `noodo-api/src/test/java/` | Absence de fabriques de données (`TestDataFactory`), de tests de contrat OpenAPI | Moyenne | Ajouter `TestDataFactory` et vérification de contrat OpenAPI |
| P3-6 | `noodo-api/pom.xml` | **JaCoCo** (seuil ≥ 85 % lignes services) et **PIT** (tests de mutation sur règles financières) absents | Haute | Configurer `jacoco-maven-plugin` et `pitest-maven` |

### P4 — Qualité du code et outillage

| # | Fichier (lignes) | Défaut constaté | Gravité | Correctif prévu |
|---|---|---|---|---|
| P4-1 | `noodo-api/pom.xml` | Absence de **Spotless**, **Checkstyle** et **SpotBugs** | Haute | Configurer les plugins Maven bloquants au build |
| P4-2 | `noodo-api/src/main/java/bf/noodo/commun/securite/JwtService.java` (93, 103, 116) | 3 `catch (Exception e)` trop larges | Moyenne | Attraper les exceptions précises (`GeneralSecurityException`, `SdkException`) |
| P4-3 | `noodo-api/src/main/java/bf/noodo/commun/securite/SecurityConfig.java` (122–129) & `RateLimitFilter.java` (56–62) | **Duplication** de l'écriture JSON `ErreurApi` dans `HttpServletResponse` | Moyenne | Extraire un composant unique `HttpErrorWriter` |
| P4-4 | `noodo-api/src/main/java/bf/noodo/commun/securite/SecurityConfig.java` (44–102) | Méthode `securityFilterChain` de **59 lignes** (> 30 lignes) | Basse | Découper en méthodes privées dédiées |
| P4-5 | `noodo-api/src/main/java/bf/noodo/commun/idempotence/IdempotenceService.java` (35–67) | Méthode `executer` de **33 lignes** (> 30 lignes) | Basse | Extraire la recherche/sauvegarde de clé |
| P4-6 | `noodo-web/src/app/core/ui/money-input/money-input.component.ts` (49–53) | Branches `if` / `else if` redondantes émettant la même valeur | Basse | Simplifier la condition |
| P4-7 | `noodo-api/src/main/java/bf/noodo/commun/erreur/CodeErreur.java` (10) | `CORPS_INVALIDE` absent du catalogue `8.4` (`VALIDATION` 400 utilisé pour JSON invalide) | Basse | Aligner sur `8.4` |
| P4-8 | `noodo-api/src/main/java/` | Javadoc absente sur plusieurs méthodes publiques (`AuthController`, `JwtService`, `OffreGuard`, `IdempotenceService`, `AuditService`) | Basse | Ajouter la Javadoc sur toutes les API publiques |

**Classes > 300 lignes** :
- Aucune classe Java > 300 lignes (`ApiExceptionHandler.java` est la plus grande avec `146` lignes).
- Frontend : `noodo-web/src/app/shared/models/dto.ts` (`339` lignes — types alignés `16.2`, justifié), `noodo-web/src/styles.scss` (`835` lignes — feuille de référence `4.4`, justifié).
- SQL : `noodo-api/src/main/resources/db/migration/V1__init.sql` (`672` lignes — source de vérité figée).

### P5 — Frontend non défini et non navigable

| # | Fichier (lignes) | Défaut constaté | Gravité | Correctif prévu (Phase 3) |
|---|---|---|---|---|
| P5-1 | `noodo-web/src/app/app.routes.ts` (1–10) | 1 seule route (`''`), aucune route paresseuse des écrans `S01..S55`/`A01..A10`, aucun guard branché, pas de page `404` | Bloquante | Déclarer les 64 routes + page 404 + guards (`authGuard`, `roleGuard`, `premiumGuard`) |
| P5-2 | `noodo-web/src/app/core/ui/` | Composants manquants : `tab-bar`, `fab`, `tile`, `donut`, `bars`, `sparkline`, `nodec-card`, `hero-card` (`4.4`) | Haute | Compléter les composants design system dans `shared/` (ou réexporter depuis `core/ui/`) |
| P5-3 | `Docs/NAVIGATION.md` | Plan de navigation route → écran → guard → API absent | Moyenne | Produire `Docs/NAVIGATION.md` |
| P5-4 | `noodo-web/package.json` | `npm audit --audit-level=high` : **84 vulnérabilités** (`7 low, 53 moderate, 21 high, 3 critical`) sur Angular `18.2.13` (`1.3`) | Haute | Décision utilisateur requise : monter de version majeure ou adapter le seuil CI |

### P6 — Frontend non connecté au backend

| # | Fichier (lignes) | Défaut constaté | Gravité | Correctif prévu (Phase 3) |
|---|---|---|---|---|
| P6-1 | `noodo-web/src/app/core/http/api.ts` (8) | URL `/api/v1` codée en dur, absence de `src/environments/environment.ts` | Moyenne | Ajouter `environment.ts` / `environment.development.ts` |
| P6-2 | `noodo-web/src/app/shared/models/dto.ts` | Types maintenus à la main, aucune génération/vérification depuis `openapi.json` | Haute | Script de génération OpenAPI → TS + check CI |
| P6-3 | `noodo-web/src/app/core/offline/` | Résolu dans le lot `B-SYNC-01` : moteur de synchro, file chiffrée, reprises progressives et arbitrage explicite des conflits | Résolu | Lots ≤ 50, clé d’idempotence stable et contrôle de version serveur |
| P6-4 | `noodo-web/e2e/socle.spec.ts` | Smoke test de la coque uniquement ; aucun scénario E2E contre le backend réel | Bloquante | Écrire le parcours E2E complet (inscription → connexion → dépense → liste → correction → hors-ligne/synchro → déconnexion) |

---

## 3. Couverture des 109 endpoints (`8.3`)

| Module | Total | Implémentés | Non conformes | Manquants | Détail |
|---|---:|---:|---:|---:|---|
| `AUTH` (`AUTH-01..09`) | 9 | 1 | 1 (`AUTH-02`) | 8 | `AUTH-02` sans cookie `noodo_refresh` ni contrôle `compte.statut` ; `AUTH-01,03..09` manquants |
| `PRO` (`PRO-01..04`) | 4 | 0 | 0 | 4 | Manquants |
| `CAT` (`CAT-01..06`) | 6 | 0 | 0 | 6 | Manquants |
| `OP` (`OP-01..08`) | 8 | 0 | 0 | 8 | Manquants |
| `TI` (`TI-01..05`) | 5 | 0 | 0 | 5 | Manquants |
| `FA` (`FA-01..10`) | 10 | 0 | 0 | 10 | Manquants |
| `AM` (`AM-01..04`) | 4 | 0 | 0 | 4 | Manquants |
| `BU` (`BU-01..04`) | 4 | 0 | 0 | 4 | Manquants |
| `NO` (`NO-01..06`) | 6 | 0 | 0 | 6 | Manquants |
| `TO` (`TO-01..05`) | 5 | 0 | 0 | 5 | Manquants |
| `DE` (`DE-01..03`) | 3 | 0 | 0 | 3 | Manquants |
| `DB` (`DB-01..03`) | 3 | 0 | 0 | 3 | Manquants |
| `EX` (`EX-01..02`) | 2 | 0 | 0 | 2 | Manquants |
| `NT` (`NT-01..04`) | 4 | 0 | 0 | 4 | Manquants |
| `SY` (`SY-01..03`) | 3 | 0 | 0 | 3 | Manquants |
| `EM` (`EM-01..04`) | 4 | 0 | 0 | 4 | Manquants |
| `PR` (`PR-01..02`) | 2 | 0 | 0 | 2 | Manquants |
| `DO` (`DO-01..03`) | 3 | 0 | 0 | 3 | Manquants |
| `AD` (`AD-01..22`) | 22 | 0 | 0 | 22 | Manquants |
| `PA` (`PA-01..02`) | 2 | 0 | 0 | 2 | Manquants (inactifs V1 : `501`) |
| **TOTAL** | **109** | **1** | **1** | **108** | **0,9 % implémentés** |

---

## 4. Couverture des écrans (`6.2` & maquettes)

| Groupe | Écrans du dossier | Existants | Manquants | Note |
|---|---|---:|---:|---|
| Accès (`S01..S08`) | 8 | 0 | 8 | Seul placeholder `/` (`SocleAccueilComponent`) présent |
| Accueil (`S09..S11`) | 3 | 0 | 3 | Manquants |
| Opérations (`S12..S18`) | 7 | 0 | 7 | Manquants |
| Tiers & Factures (`S19..S25`, `S51`) | 8 | 0 | 8 | `S26` n'existe pas dans le dossier ni les maquettes |
| Budgets & Rapports (`S27..S30`, `S40..S41`) | 6 | 0 | 6 | Manquants |
| Épargne (`S31..S39`) | 9 | 0 | 9 | Manquants |
| Synchronisation (`S42..S43`) | 2 | 0 | 2 | Manquants |
| Compte & Plus (`S44..S50`, `S52..S55`) | 11 | 0 | 11 | Manquants |
| Administration (`A01..A10`) | 10 | 0 | 10 | Manquants |
| **TOTAL** | **64** | **0** | **64** | **0 % implémentés** |

---

## 5. Couverture des tests par module

| Module | Unitaires | `@WebMvcTest` | Intégration (Testcontainers) | E2E Playwright |
|---|---:|---:|---:|---:|
| `commun` | 4 (`HorlogeMetier`, `ApiExceptionHandler`) | 0 | 7 (`SecuritySocleIT`, `IdempotenceEtOffreIT`) | — |
| `rls` / base `V1__init.sql` | — | — | 2 (`DatabaseRlsAndTriggersIT`) | — |
| `auth` | 0 | 0 | 0 | 0 |
| Tous les autres modules métier (12) | 0 | 0 | 0 | 0 |
| `noodo-web` | 13 tests Jest (`format`, `crypto`, `errorInterceptor`, 5 composants UI) | — | — | 1 smoke (`socle.spec.ts`) |

---

## 6. Écarts avec le dossier à arbitrer avant Phase 2 / Phase 3

1. **Angular 18 (`1.3`) vs `npm audit --audit-level=high` (`10.5`)** : 21 vulnérabilités `high` et 3 `critical` remontées sur `@angular/*@18.2.x` (correctif indiqué par npm : passage majeur vers Angular 22). Faut-il conserver Angular 18 (et adapter le seuil CI) ou monter de version majeure ?
2. **Nombre d'écrans** : confirmation que le périmètre cible est bien les **64 écrans** présents dans `6.2` et `Docs/NOODO_maquettes_64_ecrans/shots/` (`S01..S25`, `S27..S55`, `A01..A10`, sans `S26`).
3. **Emplacement design system** : `6.1` place les composants UI dans `core/ui/` (actuel), tandis que la consigne Phase 3 mentionne `shared/`. Faut-il déplacer vers `shared/ui/` ou conserver `core/ui/` ?
4. **Code d'erreur `CORPS_INVALIDE`** : non présent dans `8.4` (utiliser `VALIDATION` en `400` pour JSON invalide).
