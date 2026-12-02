package fr.philo.partie4.concurrence;

import fr.philo.partie3.jetons.service.PhiloJetonsApplication;
import fr.philo.partie4.Cluster;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConcurrenceTest {

    @Test
    void dixToursDeDemandesSimultanees() throws Exception {
        int n = 5, tours = 10;
        try (Cluster cluster = new Cluster(n)) {
            ExecutorService pool = Executors.newFixedThreadPool(n);
            for (int t = 0; t < tours; t++) {
                CountDownLatch depart = new CountDownLatch(1);
                for (int i = 0; i < n; i++) {
                    int p = i;
                    pool.execute(() -> {
                        try {
                            depart.await();
                            cluster.faim(p, 50);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
                }
                depart.countDown();
                int attendu = (t + 1) * n;
                Cluster.attendre("tour " + t, 20000, () -> cluster.tousLesRepas().size() == attendu);
            }
            pool.shutdown();

            List<PhiloJetonsApplication.Repas> repas = cluster.tousLesRepas();
            assertEquals(n * tours, repas.size());
            Cluster.verifierAucunChevauchement(repas);

            Files.createDirectories(Path.of("target"));
            long debut = repas.stream().mapToLong(PhiloJetonsApplication.Repas::debut).min().orElse(0);
            Files.write(Path.of("target", "repas-concurrence.txt"), repas.stream()
                    .sorted((a, b) -> Long.compare(a.debut(), b.debut()))
                    .map(r -> String.format("P%d fourchettes %s de %d ms a %d ms", r.philo(), r.fourchettes(),
                            (r.debut() - debut) / 1_000_000, (r.fin() - debut) / 1_000_000))
                    .toList());
        }
    }
}
