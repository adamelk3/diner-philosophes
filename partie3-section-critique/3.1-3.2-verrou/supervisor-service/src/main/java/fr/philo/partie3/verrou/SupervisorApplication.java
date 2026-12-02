package fr.philo.partie3.verrou;

import fr.philo.commun.LamportClock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@SpringBootApplication
@RestController
public class SupervisorApplication {

    private final Fourchettes fourchettes;
    private final LamportClock horloge = new LamportClock();

    public SupervisorApplication(@Value("${superviseur.nb-fourchettes}") int n,
                                 @Value("${superviseur.verrou}") boolean verrou,
                                 @Value("${superviseur.latence-ms}") long latence) {
        this.fourchettes = new Fourchettes(n, verrou, latence);
    }

    public static void main(String[] args) {
        SpringApplication.run(SupervisorApplication.class, args);
    }

    @PostMapping("/api/acquerir")
    public Map<String, Object> acquerir(@RequestParam int philo, @RequestParam long h) {
        horloge.update(h);
        return Map.of("accorde", fourchettes.acquerir(philo), "h", horloge.tick());
    }

    @PostMapping("/api/liberer")
    public Map<String, Object> liberer(@RequestParam int philo, @RequestParam long h) {
        horloge.update(h);
        fourchettes.liberer(philo);
        return Map.of("h", horloge.tick());
    }

    @PostMapping("/api/reset")
    public void reset(@RequestParam boolean verrou) {
        fourchettes.reinitialiser(verrou);
        horloge.reinitialiser();
    }

    @GetMapping("/api/etat")
    public Map<String, Object> etat() {
        return Map.of("mode", fourchettes.mode(), "fourchettes", fourchettes.etat(),
                "accords", fourchettes.accords(), "refus", fourchettes.refus());
    }
}
