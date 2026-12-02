package fr.philo.partie4;

import fr.philo.partie3.jetons.protocole.NoeudPhilosophe;
import fr.philo.partie3.jetons.service.PhiloJetonsApplication;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

public class Cluster implements AutoCloseable {

    @Configuration
    public static class Pannes implements WebMvcConfigurer, HandlerInterceptor {
        public volatile long latenceMs;
        public volatile double tauxRejet;
        private final Random hasard = new Random();

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(this).addPathPatterns("/api/protocole/**");
        }

        @Override
        public boolean preHandle(HttpServletRequest req, HttpServletResponse rep, Object h) throws Exception {
            try {
                if (latenceMs > 0) Thread.sleep(hasard.nextLong(latenceMs + 1));
            } catch (InterruptedException arretDuService) {
                return false;
            }
            if (hasard.nextDouble() < tauxRejet) {
                rep.sendError(503);
                return false;
            }
            return true;
        }
    }

    private final int[] ports;
    private final List<String> urls = new ArrayList<>();
    private final ConfigurableApplicationContext[] contextes;
    private final int delaiMaxMs;
    private final RestClient http = RestClient.create();

    public Cluster(int n, int delaiMaxMs) throws Exception {
        this.ports = new int[n];
        this.contextes = new ConfigurableApplicationContext[n];
        this.delaiMaxMs = delaiMaxMs;
        for (int i = 0; i < n; i++) {
            try (ServerSocket s = new ServerSocket(0)) {
                ports[i] = s.getLocalPort();
            }
            urls.add("http://localhost:" + ports[i]);
        }
        for (int i = 0; i < n; i++) demarrer(i);
    }

    public Cluster(int n) throws Exception {
        this(n, 2000);
    }

    public void demarrer(int i) {
        contextes[i] = new SpringApplicationBuilder(PhiloJetonsApplication.class, Pannes.class).run(
                "--server.port=" + ports[i], "--philo.id=" + i, "--philo.pairs=" + String.join(",", urls),
                "--philo.actif=false", "--philo.monitor-url=", "--philo.delai-max-ms=" + delaiMaxMs,
                "--logging.level.root=WARN");
    }

    public void arreter(int i) {
        contextes[i].close();
    }

    public int taille() {
        return ports.length;
    }

    public Pannes pannes(int i) {
        return contextes[i].getBean(Pannes.class);
    }

    public void faim(int i, long dureeMs) {
        http.post().uri(urls.get(i) + "/api/faim?dureeMs=" + dureeMs).retrieve().toBodilessEntity();
    }

    public NoeudPhilosophe.Instantane etat(int i) {
        return http.get().uri(urls.get(i) + "/api/etat").retrieve().body(NoeudPhilosophe.Instantane.class);
    }

    public List<PhiloJetonsApplication.Repas> repas(int i) {
        return Arrays.asList(http.get().uri(urls.get(i) + "/api/repas").retrieve().body(PhiloJetonsApplication.Repas[].class));
    }

    public List<PhiloJetonsApplication.Repas> tousLesRepas() {
        List<PhiloJetonsApplication.Repas> l = new ArrayList<>();
        for (int i = 0; i < taille(); i++) l.addAll(repas(i));
        return l;
    }

    public static void attendre(String quoi, long delaiMs, BooleanSupplier condition) throws InterruptedException {
        long fin = System.currentTimeMillis() + delaiMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > fin) throw new AssertionError("Delai depasse : " + quoi);
            Thread.sleep(50);
        }
    }

    public static void verifierAucunChevauchement(List<PhiloJetonsApplication.Repas> repas) {
        for (PhiloJetonsApplication.Repas a : repas) {
            for (PhiloJetonsApplication.Repas b : repas) {
                boolean partage = a.philo() != b.philo() && a.fourchettes().stream().anyMatch(b.fourchettes()::contains);
                if (partage && a.debut() < b.fin() && b.debut() < a.fin()) {
                    throw new AssertionError("Fourchette utilisee en meme temps par P" + a.philo() + " et P" + b.philo());
                }
            }
        }
    }

    @Override
    public void close() {
        for (ConfigurableApplicationContext c : contextes) {
            if (c != null && c.isActive()) c.close();
        }
    }
}
