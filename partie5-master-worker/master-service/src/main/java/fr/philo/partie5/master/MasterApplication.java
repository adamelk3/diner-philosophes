package fr.philo.partie5.master;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@SpringBootApplication
@RestController
public class MasterApplication {

    private final String id;
    private final List<String> workers;
    private final Ordonnanceur ordonnanceur;
    private final CalculsDistribues calculs;
    private final RestClient http = RestClient.create();
    private final ScheduledExecutorService surveillance = Executors.newSingleThreadScheduledExecutor();
    private volatile Graphe graphe = Graphe.aleatoire(10_000, 50_000, 1);

    public MasterApplication(@Value("${philo.id:P0}") String id, @Value("${master.workers}") List<String> workers,
                             @Value("${master.delai-ms:2000}") long delaiMs) {
        this.id = id;
        this.workers = workers;
        this.ordonnanceur = new Ordonnanceur(delaiMs);
        this.calculs = new CalculsDistribues(ordonnanceur);
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(1000);
        f.setReadTimeout(1000);
        RestClient sante = RestClient.builder().requestFactory(f).build();
        surveillance.scheduleWithFixedDelay(() -> workers.forEach(w -> {
            boolean repond;
            try {
                sante.get().uri(w + "/api/sante").retrieve().toBodilessEntity();
                repond = true;
            } catch (Exception e) {
                repond = false;
            }
            ordonnanceur.surveillance(w, repond);
        }), 0, 1, TimeUnit.SECONDS);
    }

    public static void main(String[] args) {
        SpringApplication.run(MasterApplication.class, args);
    }

    @PostMapping("/api/graphe")
    public Map<String, Object> genererGraphe(@RequestParam int n, @RequestParam int m, @RequestParam(defaultValue = "1") long graine) {
        verifierTaille(n, m);
        graphe = Graphe.aleatoire(n, m, graine);
        return Map.of("noeuds", n, "arcs", m);
    }

    @GetMapping("/api/graphe")
    public Map<String, Object> grapheADessiner() {
        Graphe g = graphe;
        if (g.n() > 50) return Map.of("n", g.n(), "dessinable", false);
        return Map.of("n", g.n(), "dessinable", true, "k", workers.size(), "src", g.src(), "dst", g.dst());
    }

    @PostMapping("/api/degres")
    public Map<String, Object> degres() {
        Graphe g = graphe;
        ordonnanceur.remettreAZero();
        long t0 = System.nanoTime();
        int[][] distribue = calculs.degres(g, workers, workers.size());
        long t1 = System.nanoTime();
        int[][] sequentiel = g.degresSequentiels();
        long t2 = System.nanoTime();
        Map<String, Object> r = rapport(Arrays.deepEquals(distribue, sequentiel), t1 - t0, t2 - t1);
        r.put("extrait", extrait(distribue));
        return r;
    }

    @PostMapping("/api/accessibilite")
    public Map<String, Object> accessibilite(@RequestParam int s, @RequestParam int t) {
        Graphe g = graphe;
        if (s < 0 || t < 0 || s >= g.n() || t >= g.n()) throw new IllegalArgumentException("noeud hors du graphe");
        ordonnanceur.remettreAZero();
        long t0 = System.nanoTime();
        CalculsDistribues.ResultatAccessibilite d = calculs.accessibilite(g, workers, workers.size(), s, t);
        long t1 = System.nanoTime();
        boolean seq = g.accessibleSequentiel(s, t);
        long t2 = System.nanoTime();
        Map<String, Object> r = rapport(d.accessible() == seq, t1 - t0, t2 - t1);
        r.put("accessible", d.accessible());
        r.put("niveaux", d.niveaux());
        r.put("visites", d.visites());
        r.put("chemin", d.chemin());
        return r;
    }

    @PostMapping("/api/benchmark")
    public List<Map<String, Object>> benchmark(@RequestParam(defaultValue = "10000,100000,1000000") List<Integer> tailles) {
        tailles.forEach(n -> verifierTaille(n, 5L * n));
        List<Map<String, Object>> lignes = new ArrayList<>();
        for (int n : tailles) {
            Graphe g = Graphe.aleatoire(n, 5 * n, 1);
            long t0 = System.nanoTime();
            int[][] reference = g.degresSequentiels();
            double seqMs = (System.nanoTime() - t0) / 1e6;
            List<String> dispo = ordonnanceur.disponibles(workers);
            for (int w = 1; w <= dispo.size(); w++) {
                long t1 = System.nanoTime();
                int[][] d = calculs.degres(g, dispo.subList(0, w), w);
                Map<String, Object> l = new LinkedHashMap<>();
                l.put("noeuds", n);
                l.put("arcs", g.nbArcs());
                l.put("workers", w);
                l.put("distribueMs", Math.round((System.nanoTime() - t1) / 1e5) / 10.0);
                l.put("sequentielMs", Math.round(seqMs * 10) / 10.0);
                l.put("correct", Arrays.deepEquals(d, reference));
                lignes.add(l);
            }
        }
        return lignes;
    }

    @GetMapping("/api/etat")
    public Map<String, Object> etat() {
        List<Object> w = new ArrayList<>();
        for (String url : workers) {
            try {
                Map<?, ?> e = http.get().uri(url + "/api/etat").retrieve().body(Map.class);
                w.add(Map.of("url", url, "etat", e));
            } catch (Exception ex) {
                w.add(Map.of("url", url, "etat", "injoignable"));
            }
        }
        return Map.of("id", id, "role", "Master", "noeuds", graphe.n(), "arcs", graphe.nbArcs(), "workers", w,
                "retardsIgnores", ordonnanceur.retardsIgnores.get(), "horsService", ordonnanceur.horsService(workers));
    }

    private static void verifierTaille(long n, long m) {
        if (n < 1 || n > 2_000_000 || m < 0 || m > 10_000_000) {
            throw new IllegalArgumentException("taille invalide : 1 a 2 000 000 noeuds, 0 a 10 000 000 arcs");
        }
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> invalide(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(e.getMessage());
    }

    private Map<String, Object> rapport(boolean identique, long distribueNs, long sequentielNs) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("identiqueAuSequentiel", identique);
        r.put("distribueMs", Math.round(distribueNs / 1e5) / 10.0);
        r.put("sequentielMs", Math.round(sequentielNs / 1e5) / 10.0);
        r.put("relances", ordonnanceur.relances.get());
        r.put("retardsIgnores", ordonnanceur.retardsIgnores.get());
        r.put("calculsLocaux", ordonnanceur.calculsLocaux.get());
        r.put("sautes", ordonnanceur.sautes.get());
        return r;
    }

    private static List<String> extrait(int[][] d) {
        List<String> l = new ArrayList<>();
        for (int v = 0; v < Math.min(10, d[0].length); v++) l.add("noeud " + v + " : sortant " + d[0][v] + ", entrant " + d[1][v]);
        return l;
    }
}
