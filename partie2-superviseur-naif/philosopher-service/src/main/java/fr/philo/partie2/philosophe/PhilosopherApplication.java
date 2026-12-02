package fr.philo.partie2.philosophe;

import fr.philo.commun.Cycle;
import fr.philo.commun.LamportClock;
import fr.philo.commun.MonitorClient;
import fr.philo.commun.PhiloEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Random;

@SpringBootApplication
@RestController
public class PhilosopherApplication {

    private final String id;
    private final int gauche;
    private final int droite;
    private final boolean actifAuDemarrage;
    private final RestClient superviseur;
    private final MonitorClient moniteur;
    private final LamportClock horloge = new LamportClock();
    private final Random hasard = new Random();
    private final Cycle cycle = new Cycle();
    private volatile boolean premierTour;

    public PhilosopherApplication(@Value("${philo.index}") int i, @Value("${philo.nb}") int n,
                                  @Value("${philo.superviseur-url}") String superviseurUrl,
                                  @Value("${philo.monitor-url}") String monitorUrl,
                                  @Value("${philo.actif:true}") boolean actif) {
        this.id = "P" + i;
        this.gauche = i;
        this.droite = (i + 1) % n;
        this.actifAuDemarrage = actif;
        this.superviseur = RestClient.create(superviseurUrl);
        this.moniteur = new MonitorClient(id, monitorUrl);
    }

    public static void main(String[] args) {
        SpringApplication.run(PhilosopherApplication.class, args);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void auDemarrage() {
        if (actifAuDemarrage) activer();
    }

    private void tour() throws InterruptedException {
        if (premierTour) {
            premierTour = false;
            Thread.sleep(hasard.nextInt(3000));
        }
        Thread.sleep(hasard.nextInt(500));
        moniteur.envoyer(PhiloEvent.HUNGRY, horloge.tick(), List.of());
        try {
            obtenir(gauche);
            Thread.sleep(100 + hasard.nextInt(300));
            obtenir(droite);
        } catch (RuntimeException e) {
            liberer();
            throw e;
        }
        moniteur.envoyer(PhiloEvent.EATING, horloge.tick(), List.of(gauche, droite));
        Thread.sleep(1000 + hasard.nextInt(1000));
        moniteur.envoyer(PhiloEvent.DONE, horloge.tick(), List.of());
        liberer();
    }

    private void liberer() {
        appeler("POST", "/api/fourchettes/" + gauche + "/liberer?philo=" + id);
        appeler("POST", "/api/fourchettes/" + droite + "/liberer?philo=" + id);
    }

    private void obtenir(int f) throws InterruptedException {
        while (true) {
            if (Boolean.TRUE.equals(appeler("GET", "/api/fourchettes/" + f + "/disponible?").get("disponible"))
                    && Boolean.TRUE.equals(appeler("POST", "/api/fourchettes/" + f + "/prendre?philo=" + id).get("accorde"))) {
                return;
            }
            Thread.sleep(200);
            cycle.verifier();
        }
    }

    private Map<?, ?> appeler(String methode, String chemin) {
        String uri = chemin + (chemin.endsWith("?") ? "" : "&") + "h=" + horloge.tick();
        Map<?, ?> r = methode.equals("GET")
                ? superviseur.get().uri(uri).retrieve().body(Map.class)
                : superviseur.post().uri(uri).retrieve().body(Map.class);
        horloge.update(((Number) r.get("h")).longValue());
        return r;
    }

    @PostMapping("/api/activer")
    public void activer() {
        if (!cycle.actif()) {
            horloge.reinitialiser();
            premierTour = true;
        }
        cycle.demarrer(id, this::tour);
    }

    @PostMapping("/api/desactiver")
    public void desactiver() throws InterruptedException {
        cycle.arreter();
        moniteur.vider();
    }
}
