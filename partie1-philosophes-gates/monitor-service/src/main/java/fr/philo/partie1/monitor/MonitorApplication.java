package fr.philo.partie1.monitor;

import fr.philo.commun.PhiloEvent;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@SpringBootApplication
@RestController
public class MonitorApplication {

    private final List<PhiloEvent> evenements = new ArrayList<>();

    public static void main(String[] args) {
        SpringApplication.run(MonitorApplication.class, args);
    }

    @PostMapping("/api/events")
    public synchronized void recevoir(@RequestBody PhiloEvent e) {
        evenements.add(e);
    }

    @PostMapping("/api/reset")
    public synchronized void reset() {
        evenements.clear();
    }

    @GetMapping("/api/etat")
    public synchronized Historique.Resultat etat() {
        return Historique.analyser(evenements);
    }
}
