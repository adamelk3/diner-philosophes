package fr.philo.partie3.verrou;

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

    private final int i;
    private final List<Integer> mesFourchettes;
    private final boolean actifAuDemarrage;
    private final RestClient superviseur;
    private final MonitorClient moniteur;
    private final LamportClock horloge = new LamportClock();
    private final Random hasard = new Random();
    private final Cycle cycle = new Cycle();

    public PhilosopherApplication(@Value("${philo.index}") int i, @Value("${philo.nb}") int n,
                                  @Value("${philo.superviseur-url}") String superviseurUrl,
                                  @Value("${philo.monitor-url}") String monitorUrl,
                                  @Value("${philo.actif:true}") boolean actif) {
        this.i = i;
        this.mesFourchettes = List.of(i, (i + 1) % n);
        this.actifAuDemarrage = actif;
        this.superviseur = RestClient.create(superviseurUrl);
        this.moniteur = new MonitorClient("P" + i, monitorUrl);
    }

    public static void main(String[] args) {
        SpringApplication.run(PhilosopherApplication.class, args);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void auDemarrage() {
        if (actifAuDemarrage) activer();
    }

    private void tour() throws InterruptedException {
        Thread.sleep(hasard.nextInt(200));
        moniteur.envoyer(PhiloEvent.HUNGRY, horloge.tick(), List.of());
        while (!Boolean.TRUE.equals(appeler("/api/acquerir").get("accorde"))) {
            Thread.sleep(20);
            cycle.verifier();
        }
        moniteur.envoyer(PhiloEvent.EATING, horloge.tick(), mesFourchettes);
        Thread.sleep(100 + hasard.nextInt(300));
        moniteur.envoyer(PhiloEvent.DONE, horloge.tick(), List.of());
        appeler("/api/liberer");
    }

    private Map<?, ?> appeler(String chemin) {
        Map<?, ?> r = superviseur.post().uri(chemin + "?philo=" + i + "&h=" + horloge.tick()).retrieve().body(Map.class);
        horloge.update(((Number) r.get("h")).longValue());
        return r;
    }

    @PostMapping("/api/activer")
    public void activer() {
        if (!cycle.actif()) horloge.reinitialiser();
        cycle.demarrer("P" + i, this::tour);
    }

    @PostMapping("/api/desactiver")
    public void desactiver() throws InterruptedException {
        cycle.arreter();
        moniteur.vider();
    }
}
