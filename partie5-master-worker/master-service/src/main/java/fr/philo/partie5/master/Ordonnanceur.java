package fr.philo.partie5.master;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;

public class Ordonnanceur {

    private final long delaiMs;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    public final AtomicInteger relances = new AtomicInteger();
    public final AtomicInteger retardsIgnores = new AtomicInteger();
    public final AtomicInteger calculsLocaux = new AtomicInteger();
    public final AtomicInteger sautes = new AtomicInteger();
    private final Map<String, Long> horsService = new ConcurrentHashMap<>();
    private final java.util.Set<String> enPanne = ConcurrentHashMap.newKeySet();
    static final long QUARANTAINE_MS = 10_000;

    public Ordonnanceur(long delaiMs) {
        this.delaiMs = delaiMs;
    }

    public void remettreAZero() {
        relances.set(0);
        retardsIgnores.set(0);
        calculsLocaux.set(0);
        sautes.set(0);
    }

    public boolean disponible(String worker) {
        return !enPanne.contains(worker) && horsService.getOrDefault(worker, 0L) <= System.currentTimeMillis();
    }

    public void surveillance(String worker, boolean repond) {
        if (repond) enPanne.remove(worker);
        else enPanne.add(worker);
    }

    public List<String> disponibles(List<String> workers) {
        return workers.stream().filter(this::disponible).toList();
    }

    public List<String> horsService(List<String> workers) {
        return workers.stream().filter(w -> !disponible(w)).toList();
    }

    public <T> T executer(int partition, List<String> workers, Function<String, T> appel, Supplier<T> local) {
        CompletableFuture<T> resultat = new CompletableFuture<>();
        List<String> candidats = new ArrayList<>();
        for (int essai = 0; essai < workers.size(); essai++) {
            String w = workers.get((partition + essai) % workers.size());
            if (disponible(w)) candidats.add(w);
            else if (essai == 0) sautes.incrementAndGet();
        }
        for (String worker : candidats) {
            if (resultat.isDone()) break;
            CompletableFuture<T> tentative = CompletableFuture.supplyAsync(() -> appel.apply(worker), pool);
            tentative.thenAccept(r -> {
                if (!resultat.complete(r)) retardsIgnores.incrementAndGet();
            });
            try {
                tentative.get(delaiMs, TimeUnit.MILLISECONDS);
                horsService.remove(worker);
                return resultat.join();
            } catch (TimeoutException e) {
                relances.incrementAndGet();
                horsService.put(worker, System.currentTimeMillis() + QUARANTAINE_MS);
            } catch (ExecutionException e) {
                relances.incrementAndGet();
                enPanne.add(worker);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (!resultat.isDone()) {
            calculsLocaux.incrementAndGet();
            resultat.complete(local.get());
        }
        return resultat.join();
    }

    public <T> List<T> executerTout(int k, Function<Integer, T> tache) {
        List<CompletableFuture<T>> f = new java.util.ArrayList<>();
        for (int p = 0; p < k; p++) {
            int partition = p;
            f.add(CompletableFuture.supplyAsync(() -> tache.apply(partition), pool));
        }
        return f.stream().map(CompletableFuture::join).toList();
    }
}
