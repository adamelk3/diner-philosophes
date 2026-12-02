package fr.philo.partie5.worker;

import fr.philo.commun.Taches;
import fr.philo.commun.Taches.Expansion;
import fr.philo.commun.Taches.Partition;
import fr.philo.commun.Taches.ResultatDegres;
import fr.philo.commun.Taches.Successeurs;
import fr.philo.commun.Taches.TacheDegres;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootApplication
@RestController
public class WorkerApplication {

    private final String id;
    private volatile long latenceMs;
    private volatile double tauxEchec;
    private final Random hasard = new Random();
    private final AtomicInteger taches = new AtomicInteger();
    private final Map<String, Map<Integer, List<Integer>>> partitions = new ConcurrentHashMap<>();

    public WorkerApplication(@Value("${philo.id}") String id, @Value("${worker.latence-ms:0}") long latenceMs,
                             @Value("${worker.taux-echec:0}") double tauxEchec) {
        this.id = id;
        this.latenceMs = latenceMs;
        this.tauxEchec = tauxEchec;
    }

    public static void main(String[] args) {
        SpringApplication.run(WorkerApplication.class, args);
    }

    @PostMapping("/api/degres")
    public ResultatDegres degres(@RequestBody TacheDegres t) throws InterruptedException {
        simulerPanne();
        return Taches.calculerDegres(t);
    }

    @PutMapping("/api/partitions")
    public void recevoirPartition(@RequestBody Partition p) throws InterruptedException {
        simulerPanne();
        Map<Integer, List<Integer>> adj = new ConcurrentHashMap<>();
        for (int i = 0; i < p.src().length; i++) adj.computeIfAbsent(p.src()[i], v -> new ArrayList<>()).add(p.dst()[i]);
        partitions.keySet().removeIf(cle -> !cle.startsWith(p.job() + "/"));
        partitions.put(p.job() + "/" + p.partition(), adj);
    }

    @PostMapping("/api/successeurs")
    public Successeurs successeurs(@RequestBody Expansion e) throws InterruptedException {
        Map<Integer, List<Integer>> adj = partitions.get(e.job() + "/" + e.partition());
        if (adj == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "partition inconnue");
        simulerPanne();
        List<int[]> arcs = new ArrayList<>();
        for (int v : e.frontiere()) {
            for (int w : adj.getOrDefault(v, List.of())) arcs.add(new int[]{v, w});
        }
        return new Successeurs(arcs.stream().mapToInt(a -> a[0]).toArray(), arcs.stream().mapToInt(a -> a[1]).toArray());
    }

    @PostMapping("/api/reglages")
    public void reglages(@RequestParam long latenceMs, @RequestParam double tauxEchec) {
        if (latenceMs < 0 || tauxEchec < 0 || tauxEchec > 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "reglages invalides");
        this.latenceMs = latenceMs;
        this.tauxEchec = tauxEchec;
    }

    @GetMapping("/api/sante")
    public Map<String, Object> sante() {
        if (hasard.nextDouble() < tauxEchec) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "en panne");
        return Map.of("ok", true);
    }

    @GetMapping("/api/etat")
    public Map<String, Object> etat() {
        return Map.of("id", id, "role", "Worker", "taches", taches.get(), "latenceMs", latenceMs, "tauxEchec", tauxEchec);
    }

    private void simulerPanne() throws InterruptedException {
        taches.incrementAndGet();
        if (latenceMs > 0) Thread.sleep(latenceMs);
        if (hasard.nextDouble() < tauxEchec) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "panne simulee");
    }
}
