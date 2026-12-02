package fr.philo.partie3.jetons.service;

import fr.philo.commun.MonitorClient;
import fr.philo.commun.PhiloEvent;
import fr.philo.partie3.jetons.protocole.Messages;
import fr.philo.partie3.jetons.protocole.NoeudPhilosophe;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@SpringBootApplication
@RestController
public class PhiloJetonsApplication {

    public record Repas(int philo, List<Integer> fourchettes, long debut, long fin) {
    }

    private final int id;
    private final NoeudPhilosophe noeud;
    private final HttpTransport transport;
    private final MonitorClient moniteur;
    private final Random hasard = new Random();
    private final ScheduledExecutorService taches = Executors.newScheduledThreadPool(4);
    private final List<Repas> repas = new ArrayList<>();
    private volatile CompletableFuture<Void> repasAccorde = new CompletableFuture<>();
    private volatile long debutRepas;
    private volatile boolean actif;
    private Thread boucle;

    public PhiloJetonsApplication(@Value("${philo.id}") int id, @Value("${philo.pairs}") List<String> pairs,
                                  @Value("${philo.monitor-url:}") String monitorUrl,
                                  @Value("${philo.actif:true}") boolean actif,
                                  @Value("${philo.delai-max-ms:2000}") int delaiMaxMs) {
        this.id = id;
        this.actif = actif;
        this.transport = new HttpTransport(pairs, delaiMaxMs);
        this.moniteur = new MonitorClient("P" + id, monitorUrl);
        this.noeud = new NoeudPhilosophe(id, pairs.size(), transport, hasard);
        noeud.setEcouteur(new NoeudPhilosophe.Ecouteur() {
            public void faim(Messages.Demande d) {
                if (PhiloJetonsApplication.this.actif) moniteur.envoyer(PhiloEvent.HUNGRY, d.ts(), List.of());
            }

            public void mange(Messages.Demande d, long h) {
                debutRepas = System.nanoTime();
                if (PhiloJetonsApplication.this.actif) moniteur.envoyer(PhiloEvent.EATING, h, d.fourchettes());
                repasAccorde.complete(null);
            }

            public void finRepas(Messages.Demande d, long h) {
                synchronized (repas) {
                    repas.add(new Repas(id, d.fourchettes(), debutRepas, System.nanoTime()));
                }
                if (PhiloJetonsApplication.this.actif) moniteur.envoyer(PhiloEvent.DONE, h, List.of());
            }
        });
    }

    public static void main(String[] args) {
        SpringApplication.run(PhiloJetonsApplication.class, args);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void demarrer() {
        taches.scheduleAtFixedRate(noeud::retransmettre, 1, 1, TimeUnit.SECONDS);
        if (actif) activer();
    }

    @PostMapping("/api/activer")
    public synchronized void activer() {
        actif = true;
        if (boucle == null) {
            boucle = new Thread(this::boucler, "P" + id);
            boucle.setDaemon(true);
            boucle.start();
        }
    }

    @PostMapping("/api/desactiver")
    public synchronized void desactiver() {
        actif = false;
        moniteur.vider();
    }

    private void boucler() {
        try {
            while (true) {
                synchronized (this) {
                    if (!actif) {
                        boucle = null;
                        return;
                    }
                }
                Thread.sleep(300 + hasard.nextInt(1200));
                if (!actif) continue;
                CompletableFuture<Void> accorde = new CompletableFuture<>();
                repasAccorde = accorde;
                noeud.avoirFaim();
                accorde.join();
                Thread.sleep(300 + hasard.nextInt(1200));
                noeud.finirDeManger();
            }
        } catch (InterruptedException arret) {
            synchronized (this) {
                boucle = null;
            }
        }
    }

    @PostMapping("/api/protocole/demande")
    public void demande(@RequestBody Messages.Demande d) {
        noeud.recevoirDemande(d);
    }

    @PostMapping("/api/protocole/liberation")
    public void liberation(@RequestBody Messages.Liberation l) {
        noeud.recevoirLiberation(l);
    }

    @PostMapping("/api/protocole/jeton")
    public void jeton(@RequestBody Messages.Jeton j) {
        noeud.recevoirJeton(j);
    }

    @GetMapping("/api/etat")
    public NoeudPhilosophe.Instantane etat() {
        return noeud.instantane();
    }

    @GetMapping("/api/repas")
    public List<Repas> repas() {
        synchronized (repas) {
            return List.copyOf(repas);
        }
    }

    @PostMapping("/api/faim")
    public synchronized void faim(@RequestParam(defaultValue = "300") long dureeMs) {
        if (actif || boucle != null) throw new IllegalStateException("la boucle automatique est active");
        if (noeud.getEtat() != NoeudPhilosophe.Etat.PENSE) throw new IllegalStateException("repas deja en cours");
        CompletableFuture<Void> accorde = new CompletableFuture<>();
        repasAccorde = accorde;
        noeud.avoirFaim();
        accorde.thenRunAsync(() -> {
            try {
                Thread.sleep(dureeMs);
                noeud.finirDeManger();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, taches);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> invalide(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<String> conflit(IllegalStateException e) {
        return ResponseEntity.status(409).body(e.getMessage());
    }

    @PreDestroy
    public void arreter() {
        taches.shutdownNow();
        transport.arreter();
    }
}
