package fr.philo.partie2.superviseur;

import fr.philo.commun.LamportClock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@SpringBootApplication
@RestController
public class SupervisorApplication {

    private final SuperviseurNaif superviseur;
    private final LamportClock horloge = new LamportClock();

    public SupervisorApplication(@Value("${superviseur.nb-fourchettes}") int n, @Value("${superviseur.latence-ms}") long latence) {
        this.superviseur = new SuperviseurNaif(n, latence);
    }

    public static void main(String[] args) {
        SpringApplication.run(SupervisorApplication.class, args);
    }

    @GetMapping("/api/fourchettes/{f}/disponible")
    public Map<String, Object> disponible(@PathVariable int f, @RequestParam long h) {
        horloge.update(h);
        return Map.of("disponible", superviseur.disponible(f), "h", horloge.tick());
    }

    @PostMapping("/api/fourchettes/{f}/prendre")
    public Map<String, Object> prendre(@PathVariable int f, @RequestParam String philo, @RequestParam long h) {
        horloge.update(h);
        return Map.of("accorde", superviseur.prendre(f, philo), "h", horloge.tick());
    }

    @PostMapping("/api/fourchettes/{f}/liberer")
    public Map<String, Object> liberer(@PathVariable int f, @RequestParam String philo, @RequestParam long h) {
        horloge.update(h);
        superviseur.liberer(f, philo);
        return Map.of("h", horloge.tick());
    }

    @PostMapping("/api/reset")
    public void reset() {
        superviseur.reinitialiser();
        horloge.reinitialiser();
    }

    @GetMapping("/api/fourchettes")
    public List<String> etat() {
        return superviseur.etat();
    }
}
