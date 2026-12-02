# Le dîner des philosophes en microservices

Java 21, Spring Boot 3.3, Maven (wrapper fourni, rien à installer à part Java). Pas de Docker.
Les explications sont dans [EXPLICATIONS.md](EXPLICATIONS.md).

| Dossier | Contenu |
|---|---|
| `commun/` | Horloge de Lamport, événements, client du moniteur, messages Master-Worker |
| `partie1-philosophes-gates/` | 1. Philosophes gâtés et moniteur |
| `partie2-superviseur-naif/` | 2. Superviseur naïf et ses failles |
| `partie3-section-critique/3.1-3.2-verrou/` | 3.1 sans verrou, 3.2 avec verrou |
| `partie3-section-critique/3.3-jetons/` | 3.3 protocole à jetons, sans superviseur |
| `partie4-tests/` | 4. Tests unitaires, d'intégration, de concurrence, de résilience, et [ANALYSE.md](partie4-tests/ANALYSE.md) |
| `partie5-master-worker/` | 5. Master-Worker sur un graphe |
| `tableau-de-bord/` | Tableau de bord : une page par partie, services en ligne |

## Compiler et lancer les tests

```powershell
.\mvnw.cmd install              # compile tout et lance les 36 tests (résultats visibles page 4, bouton « Relancer les tests » sur cette page)
.\mvnw.cmd -DskipTests install  # compile seulement
```

## Lancer

```powershell
.\lancer.ps1      # démarre tous les services (en pause) et le tableau de bord : http://localhost:8000
.rreter.ps1     # arrête tout
```

Les 28 services sont prêts 30 à 60 s après `lancer.ps1` (page Services : 28/28). Ensuite, choisir une partie dans le menu l'active **immédiatement** (moins d'une seconde) : ses philosophes démarrent, ceux des autres parties sont mis en pause, le moniteur et le superviseur sont remis à zéro. Le bouton en haut de la page met la partie en pause ou la relance. La partie 4 (tests) affiche les résultats du dernier `.\mvnw.cmd install`. Page 5 : chaque Worker (P1 à P4) a des boutons Normal / Lent / En panne.

| Service | Ports |
|---|---|
| Tableau de bord | 8000 |
| Moniteur (parties 1 à 3.3) | 8070 |
| 1 | philosophes 8101 à 8105 |
| 2 | superviseur 8090, philosophes 8201 à 8205 |
| 3.1 / 3.2 | superviseur 8091 (verrou désactivé en 3.1, activé en 3.2), philosophes 8301 à 8305 |
| 3.3 | philosophes 8401 à 8405 |
| 5 | philosophe P0 = Master 8600, philosophes P1 à P4 = Workers 8601 à 8604 |
