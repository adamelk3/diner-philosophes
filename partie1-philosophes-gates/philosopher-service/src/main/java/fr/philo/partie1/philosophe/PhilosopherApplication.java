package fr.philo.partie1.philosophe;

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

import java.util.List;
import java.util.Random;

@SpringBootApplication
@RestController
public class PhilosopherApplication {

    private final String id;
    private final boolean actifAuDemarrage;
    private final MonitorClient moniteur;
    private final LamportClock horloge = new LamportClock();
    private final Random hasard = new Random();
    private final Cycle cycle = new Cycle();

    public PhilosopherApplication(@Value("${philo.id}") String id, @Value("${philo.monitor-url}") String monitorUrl,
                                  @Value("${philo.actif:true}") boolean actif) {
        this.id = id;
        this.actifAuDemarrage = actif;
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
        Thread.sleep(300 + hasard.nextInt(1500));
        moniteur.envoyer(PhiloEvent.HUNGRY, horloge.tick(), List.of());
        moniteur.envoyer(PhiloEvent.EATING, horloge.tick(), List.of());
        Thread.sleep(300 + hasard.nextInt(1500));
        moniteur.envoyer(PhiloEvent.DONE, horloge.tick(), List.of());
    }

    @PostMapping("/api/activer")
    public void activer() {
        if (!cycle.actif()) horloge.reinitialiser();
        cycle.demarrer(id, this::tour);
    }

    @PostMapping("/api/desactiver")
    public void desactiver() throws InterruptedException {
        cycle.arreter();
        moniteur.vider();
    }
}
