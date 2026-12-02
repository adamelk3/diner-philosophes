# Explications du projet – Le dîner des philosophes en microservices

Les ports et le lancement sont dans le [README](README.md).

Chaque philosophe est un microservice Spring Boot ; ils communiquent en HTTP (JSON).
La partie 3.4 (ZooKeeper) n'est pas faite.

## 0. Éléments communs (`commun/`)

- **Horloge de Lamport** (`LamportClock`) : `tick()` avant un événement local ou un envoi ; `update(h')` à la réception : `h = max(h, h') + 1`. Si a précède b (causalement), alors L(a) < L(b).
- **Événements** (`PhiloEvent`) : HUNGRY (a faim), EATING (mange, avec ses fourchettes), DONE (a fini), chacun horodaté par l'horloge du philosophe.
- **Client du moniteur** (`MonitorClient`) : envoie les événements en arrière-plan ; si le moniteur est absent, le philosophe continue.
- **Messages Master-Worker** (`Taches`) : pour la partie 5.

## Partie 1 – Philosophes gâtés

Chaque philosophe a toutes les ressources : il boucle penser → avoir faim → manger → finir, avec des durées aléatoires, et envoie HUNGRY, EATING, DONE au moniteur.

Le **moniteur** reçoit les événements dans le désordre (réseau). Il les trie par (horloge de Lamport, nom du philosophe), ce qui donne un ordre total compatible avec la causalité, puis rejoue l'historique pour obtenir l'état de chacun (PENSE / AFFAME / MANGE), son nombre de repas, et les **violations** : deux philosophes qui utilisent la même fourchette en même temps. Le tableau de bord (http://localhost:8000) affiche l'état, les violations et les derniers événements.

À noter : l'ordre de Lamport n'est pas l'ordre réel. Deux événements concurrents (sans lien causal) peuvent être classés dans un ordre différent de celui où ils se sont produits.

## Partie 2 – Superviseur naïf

Le superviseur garde, pour chaque fourchette, son détenteur. Le philosophe i demande « Fi est-elle libre ? », la prend, puis fait de même pour F(i+1) **en gardant la première**. Les requêtes portent l'horloge de Lamport du philosophe, et la réponse renvoie celle du superviseur.

Les failles, démontrées par `FaillesSuperviseurNaifTest` (chaque test réussit parce que la faille existe) :

| Test | Faille |
|---|---|
| `interblocage` | Les 5 prennent leur fourchette gauche en même temps : chacun attend la droite, tenue par son voisin. Attente circulaire, plus personne ne mange. |
| `courseCritique` | « Lire puis écrire » sans verrou : deux requêtes simultanées obtiennent la même fourchette. |
| `reponsePerimee` | « Disponible ? » puis « Prendre » sont deux requêtes : entre les deux, la réponse peut devenir fausse. |
| `liberationParUnAutre` | Le superviseur ne vérifie pas qui libère : un philosophe peut libérer la fourchette d'un autre. |
| `accaparement` | Aucun contrôle : un philosophe peut prendre toutes les fourchettes, les autres ne mangent jamais. |
| `perteDEtatAuRedemarrage` | Point unique de défaillance : l'état est en mémoire, un redémarrage l'oublie. |

En réel (page 2 du tableau de bord), les philosophes mangent quelques repas puis l'interblocage arrive, en général entre 3 et 30 s : tous AFFAME, et chaque Pi tient Fi en attendant F(i+1). La page liste aussi les 6 failles démontrées par les tests.

## Partie 3.1 / 3.2 – Section critique

Le philosophe i demande **ses deux fourchettes en une seule requête**. Le superviseur (classe `Fourchettes`) vérifie que Fi et F(i+1) sont libres, et soit réserve les deux, soit refuse. En cas de refus le philosophe ne garde rien et réessaie : plus d'interblocage, car personne n'attend en tenant une fourchette.

Un seul superviseur sert aux deux : le tableau de bord choisit le mode (`POST /api/reset?verrou=false|true`). `SectionCritiqueTest` montre les deux cas : P0 et P1 demandent F1 au même instant ; sans verrou les deux l'obtiennent, avec verrou un seul.

- **3.1, sans verrou** : la vérification et la réservation ne sont pas atomiques. Deux requêtes traitées en même temps par deux threads du serveur peuvent toutes deux voir la fourchette libre et la réserver. En réel, le moniteur détecte des violations (≈ 12 en 25 s).
- **3.2, avec verrou** : un `ReentrantLock` entoure « vérifier + réserver » (et la libération). Un seul thread à la fois est dans la section critique, donc l'opération est atomique : 0 violation (≈ 115 repas en 25 s).

Le superviseur reste un point central (goulot d'étranglement, point unique de défaillance), et un philosophe malchanceux peut être refusé longtemps (pas de garantie d'équité).

## Partie 3.3 – Protocole à jetons, sans superviseur

N microservices philosophes. Chaque fourchette Fi a un **jeton** ; au départ Pi détient le jeton de Fi. Seul le détenteur d'un jeton peut utiliser la fourchette. Le protocole est dans `NoeudPhilosophe` (sans réseau, donc testable seul) ; le réseau est dans `HttpTransport`.

**Règle d'attribution.** Pi demande sa fourchette Fi et une autre fourchette tirée au hasard parmi les N-1 autres (pas forcément voisine).

**Messages.** `Demande(de, ts, fourchettes)`, `Liberation(de, ts, horloge)`, `Jeton(de, fourchette, generation, horloge)`.

**Les règles :**

1. **Faim** : Pi crée sa demande horodatée (Lamport), la range dans sa file et la **diffuse à tous**.
2. **Réception d'une demande** : elle est rangée dans la file (une seule par philosophe ; un doublon ou une demande déjà satisfaite est ignoré).
3. **Transfert** : chaque jeton détenu et non utilisé part vers la demande **la plus prioritaire** qui concerne cette fourchette. Priorité : plus petit ts, puis plus petit id (ordre total).
4. **Repas** : Pi mange quand il détient ses deux jetons.
5. **Fin du repas** : Pi retire sa demande, diffuse une libération ; la règle 3 redistribue ses jetons.

**Exclusion mutuelle.** Un jeton par fourchette, et un jeton n'est jamais copié : le détenteur le retire de son ensemble au moment de l'envoyer. Chaque transfert augmente sa **génération** ; un jeton reçu avec une génération déjà vue est un doublon (retransmission) et est ignoré.

**Pas d'interblocage, pas de famine.** Toutes les demandes sont classées dans un même ordre total (ts, id). La demande la plus ancienne du système est la plus prioritaire pour chacune de ses deux fourchettes : chaque détenteur finit par lui céder le jeton (immédiatement s'il ne mange pas, à la fin de son repas sinon). Elle obtient donc ses deux jetons et mange ; ensuite la suivante devient la plus ancienne, etc. Une nouvelle demande reçoit un ts plus grand que les demandes déjà connues : elle ne peut pas doubler indéfiniment une demande ancienne.

**Concurrence et retransmission.** Les méthodes de `NoeudPhilosophe` sont `synchronized` (plusieurs requêtes HTTP arrivent en même temps). Les envois sont asynchrones ; un envoi qui échoue (pair arrêté, délai dépassé) est refait toutes les 200 ms ; un philosophe affamé rediffuse sa demande chaque seconde. Les doublons sont sans effet (règles 2 et générations).

**Trace de demandes simultanées.** `TraceSimultaneeTest` fait avoir faim aux 5 philosophes au même instant, livre les messages un par un et écrit la trace dans `target/trace-5-philosophes.txt`. Exemple : tous ont ts = 1, donc l'ordre est donné par l'id ; P0 mange en premier, puis P1, P2, P3, P4, chacun une fois, sans fourchette partagée.

**Limite.** L'état n'est pas sauvegardé : si un philosophe tombe en panne alors qu'il détient des jetons d'autres fourchettes, ces jetons sont perdus et les philosophes qui en ont besoin attendent indéfiniment (un redémarrage ne les rend pas). Il faudrait un mécanisme de régénération de jetons (détection de panne + consensus).

## Partie 4 – Tests

Voir [partie4-tests/ANALYSE.md](partie4-tests/ANALYSE.md) : tests unitaires (JUnit 5 + Mockito), tests d'intégration (vrais services Spring Boot), tests de concurrence (demandes simultanées) et tests de résilience (délais, pertes, indisponibilité).

## Partie 5 – Master-Worker sur un graphe

Comme le demande le sujet, ce sont des philosophes : **P0 joue le rôle de Master** (il a le graphe, découpe le travail et rassemble les résultats) et **P1 à P4 sont les Workers** (ils calculent). Communication en HTTP/JSON.

**Partitionnement.** Le nœud v appartient à la partition v mod k (k = nombre de Workers). Simple et équilibré pour un graphe aléatoire.

**Degrés des nœuds.** La partition p reçoit les arcs dont l'origine ou la destination est dans p. Le Worker ne compte que pour **ses** nœuds : sortant de v si src = v, entrant de v si dst = v. Un arc u → v dont u et v sont dans deux partitions différentes est envoyé aux deux, mais chacune ne compte que son extrémité : **pas de double comptage**. Le Master fusionne les résultats et les compare au calcul séquentiel.

**Worker lent ou indisponible** (`Ordonnanceur`). Une tâche est envoyée au Worker p mod k. Le Master **surveille** chaque Worker toutes les secondes (`/api/sante`) : un Worker en panne est **sauté** (il ne reçoit plus de tâches, ses partitions vont directement au Worker suivant) jusqu'à ce qu'il réponde de nouveau. Si un Worker échoue pendant un calcul, ou ne répond pas dans le délai (2 s), la tâche est relancée sur le suivant ; un Worker en retard est sauté 10 s. Si tous sont hors service, le Master calcule lui-même. Un seul résultat est retenu par partition : une réponse arrivée en retard est ignorée. Le résultat reste donc juste. Démonstration : page 5, bouton « Lent » (P1 répond en 3 s) ou « En panne » (P1 ne renvoie que des erreurs) sur un Worker, puis « Calculer » ; la réponse indique `relances`, `retardsIgnores`, `calculsLocaux` et `identiqueAuSequentiel: true`.

**Accessibilité s → t en parallèle.** Parcours en largeur niveau par niveau. À chaque niveau, la frontière est découpée par partition ; chaque Worker renvoie les successeurs de ses nœuds (il reçoit ses arcs sortants une fois, à la première demande). Le Master marque les nouveaux nœuds visités (en notant qui les a fait découvrir, ce qui donne un plus court chemin de s à t) et forme la frontière suivante ; on s'arrête si t est atteint ou si la frontière est vide.

**Dessin (graphe de 50 nœuds au plus).** La page 5 dessine le graphe : chaque nœud a la couleur du Worker qui le traite (P1 à P4, nœuds regroupés par Worker sur le cercle), les arcs sont des flèches, et après le calcul d'accessibilité le chemin de s à t est surligné. Au-delà de 50 nœuds, seuls les chiffres sont affichés.

**Performances** (mesurées avec `POST /api/benchmark` du Master, 1 à 4 Workers sur la même machine, graphe à 5 arcs par nœud) :

| Nœuds | Séquentiel | Réparti, 1 Worker | Réparti, 4 Workers |
|---|---|---|---|
| 10 000 | 1,7 ms | 474 ms | 263 ms |
| 100 000 | 3,7 ms | 90 ms | 143 ms |
| 1 000 000 | 52 ms | 864 ms | 604 ms |

Le réparti est 10 à 100 fois plus lent : le calcul (une addition par arc) est minuscule face au coût de sérialiser et d'envoyer les arcs en JSON. Plus de Workers aide un peu sur les gros graphes, mais la partie séquentielle (préparer les partitions, fusionner) et la communication dominent (loi d'Amdahl). La répartition devient utile quand le calcul par donnée est cher, ou quand les données sont déjà réparties et ne doivent pas transiter par le Master.
