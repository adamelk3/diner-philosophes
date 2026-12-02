# Partie 4 – Tests et analyse

Lancement : `.\mvnw.cmd install` à la racine (ou `.\mvnw.cmd test -pl partie4-tests` après une compilation).
Les tests portent sur le protocole à jetons de la partie 3.3.

## 1. Ce qui est testé

| Classe | Type | Ce qui est vérifié |
|---|---|---|
| `unitaires/NoeudPhilosopheTest` (17) | JUnit 5 + Mockito | Un philosophe seul ; le réseau (`Transport`) et le hasard (`Random`) sont des mocks. Demandes horodatées (diffusion, horloge de Lamport, mémorisation, demande déjà satisfaite ignorée), jetons (cession, priorité au plus ancien puis au plus petit id, doublon ignoré, génération), attribution et libération (repas avec deux jetons, jeton en cours d'usage non cédé, diffusion de la libération), erreurs (faim deux fois, fin sans repas, messages invalides, configuration invalide). |
| `integration/ApiPhilosopheTest` (3) | `@SpringBootTest` + MockMvc | L'API HTTP d'un philosophe : une demande reçue est mémorisée et le jeton cédé ; message invalide (fourchettes identiques, émetteur inconnu, fourchette inexistante, JSON illisible) → 400 ; « faim » pendant un repas → 409. |
| `integration/IntegrationTest` (2) | Spring Boot | 5 vrais microservices sur de vrais ports HTTP : la demande est diffusée, le jeton est transféré, P0 mange puis libère ; puis les 5 ont faim en même temps et chacun mange. |
| `concurrence/ConcurrenceTest` (1) | Spring Boot | 10 tours de 5 demandes lancées au même instant (`CountDownLatch`) : 50 repas, aucune fourchette utilisée par deux philosophes en même temps. |
| `resilience/ResilienceTest` (3) | Spring Boot | Réponses lentes (0 à 400 ms) avec un délai d'attente de 200 ms (renvois et doublons) ; 40 % des messages rejetés (503) ; un philosophe arrêté puis redémarré. |

Les pannes sont simulées côté serveur par un intercepteur ajouté seulement dans les tests (`Cluster.Pannes`) : le code de production n'en contient pas.

**Exclusion mutuelle.** Chaque service enregistre ses repas (philosophe, fourchettes, début, fin, en `System.nanoTime()`, même horloge pour tous car même machine). `Cluster.verifierAucunChevauchement` vérifie que deux repas qui partagent une fourchette ne se chevauchent jamais dans le temps. On vérifie aussi qu'il y a toujours exactement N jetons, ni perdus ni dupliqués.

Hors de la partie 4 : `FaillesSuperviseurNaifTest` (6 tests, partie 2) montre les failles du superviseur naïf, `SectionCritiqueTest` (3 tests, partie 3.1/3.2) la course critique sans verrou et son absence avec verrou, et `TraceSimultaneeTest` (partie 3.3) écrit la trace de 5 demandes simultanées dans `target/trace-5-philosophes.txt`.

## 2. Résultats

- 26 tests de la partie 4, tous réussis (≈ 25 s, surtout le démarrage des services).
- Concurrence : 50 repas en ≈ 7 s ; la chronologie est écrite dans `partie4-tests/target/repas-concurrence.txt`.
- Résilience : malgré les délais et les pertes, chacun finit par manger, sans chevauchement et sans jeton dupliqué. Les messages perdus sont renvoyés par `HttpTransport` toutes les 200 ms ; une demande non satisfaite est en plus rediffusée chaque seconde.

## 3. Limites

- Les tests montrent l'absence d'erreur sur les exécutions jouées, pas sur toutes les exécutions possibles (ce serait le rôle d'une vérification formelle, par exemple un modèle TLA+).
- Les durées sont courtes et tous les services tournent sur une seule machine : pas de vraie latence réseau.
- Panne franche d'un philosophe qui détient des jetons d'autres fourchettes : ces jetons sont perdus (l'état n'est pas sauvegardé) et les philosophes qui en ont besoin attendent indéfiniment. Le test de redémarrage ne couvre que le cas où le philosophe arrêté n'avait encore rien cédé ni reçu.
