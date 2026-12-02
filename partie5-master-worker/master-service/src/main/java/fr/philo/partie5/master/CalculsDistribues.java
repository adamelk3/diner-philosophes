package fr.philo.partie5.master;

import fr.philo.commun.Taches;
import fr.philo.commun.Taches.Expansion;
import fr.philo.commun.Taches.Partition;
import fr.philo.commun.Taches.ResultatDegres;
import fr.philo.commun.Taches.Successeurs;
import fr.philo.commun.Taches.TacheDegres;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CalculsDistribues {

    private final RestClient http = RestClient.create();
    private final Ordonnanceur ordonnanceur;

    public CalculsDistribues(Ordonnanceur ordonnanceur) {
        this.ordonnanceur = ordonnanceur;
    }

    public int[][] degres(Graphe g, List<String> workers, int k) {
        List<ResultatDegres> resultats = ordonnanceur.executerTout(k, p -> {
            TacheDegres t = tacheDegres(g, k, p);
            return ordonnanceur.executer(p, workers,
                    w -> http.post().uri(w + "/api/degres").body(t).retrieve().body(ResultatDegres.class),
                    () -> Taches.calculerDegres(t));
        });
        int[][] d = new int[2][g.n()];
        for (ResultatDegres r : resultats) {
            for (int i = 0; i < r.noeuds().length; i++) {
                d[0][r.noeuds()[i]] = r.sortant()[i];
                d[1][r.noeuds()[i]] = r.entrant()[i];
            }
        }
        return d;
    }

    static TacheDegres tacheDegres(Graphe g, int k, int p) {
        List<Integer> arcs = new ArrayList<>();
        for (int i = 0; i < g.nbArcs(); i++) {
            if (g.src()[i] % k == p || g.dst()[i] % k == p) arcs.add(i);
        }
        return new TacheDegres(p, k, g.n(), arcs.stream().mapToInt(i -> g.src()[i]).toArray(),
                arcs.stream().mapToInt(i -> g.dst()[i]).toArray());
    }

    public record ResultatAccessibilite(boolean accessible, int niveaux, int visites, List<Integer> chemin) {
    }

    public ResultatAccessibilite accessibilite(Graphe g, List<String> workers, int k, int s, int t) {
        String job = UUID.randomUUID().toString();
        List<Partition> partitions = new ArrayList<>();
        for (int p = 0; p < k; p++) partitions.add(partition(g, job, k, p));
        List<List<Integer>> adj = g.successeurs();

        boolean[] vu = new boolean[g.n()];
        int[] parent = new int[g.n()];
        vu[s] = true;
        List<Integer> frontiere = List.of(s);
        int niveaux = 0, visites = 1;
        while (!frontiere.isEmpty() && !vu[t]) {
            List<Integer> courante = frontiere;
            List<Successeurs> resultats = ordonnanceur.executerTout(k, p -> {
                int[] mesNoeuds = courante.stream().filter(v -> v % k == p).mapToInt(Integer::intValue).toArray();
                if (mesNoeuds.length == 0) return new Successeurs(new int[0], new int[0]);
                Expansion e = new Expansion(job, p, mesNoeuds);
                return ordonnanceur.executer(p, workers, w -> expansion(w, partitions.get(p), e), () -> successeursLocal(adj, mesNoeuds));
            });
            List<Integer> suivante = new ArrayList<>();
            for (Successeurs r : resultats) {
                for (int i = 0; i < r.vers().length; i++) {
                    int w = r.vers()[i];
                    if (!vu[w]) {
                        vu[w] = true;
                        parent[w] = r.de()[i];
                        visites++;
                        suivante.add(w);
                    }
                }
            }
            frontiere = suivante;
            niveaux++;
        }
        List<Integer> chemin = new ArrayList<>();
        if (vu[t]) {
            for (int v = t; v != s; v = parent[v]) chemin.add(0, v);
            chemin.add(0, s);
        }
        return new ResultatAccessibilite(vu[t], niveaux, visites, chemin);
    }

    private Successeurs expansion(String worker, Partition p, Expansion e) {
        try {
            return http.post().uri(worker + "/api/successeurs").body(e).retrieve().body(Successeurs.class);
        } catch (HttpClientErrorException.NotFound inconnue) {
            http.put().uri(worker + "/api/partitions").body(p).retrieve().toBodilessEntity();
            return http.post().uri(worker + "/api/successeurs").body(e).retrieve().body(Successeurs.class);
        }
    }

    static Partition partition(Graphe g, String job, int k, int p) {
        List<Integer> arcs = new ArrayList<>();
        for (int i = 0; i < g.nbArcs(); i++) {
            if (g.src()[i] % k == p) arcs.add(i);
        }
        return new Partition(job, p, arcs.stream().mapToInt(i -> g.src()[i]).toArray(),
                arcs.stream().mapToInt(i -> g.dst()[i]).toArray());
    }

    private static Successeurs successeursLocal(List<List<Integer>> adj, int[] noeuds) {
        List<int[]> arcs = new ArrayList<>();
        for (int v : noeuds) {
            for (int w : adj.get(v)) arcs.add(new int[]{v, w});
        }
        return new Successeurs(arcs.stream().mapToInt(a -> a[0]).toArray(), arcs.stream().mapToInt(a -> a[1]).toArray());
    }
}
