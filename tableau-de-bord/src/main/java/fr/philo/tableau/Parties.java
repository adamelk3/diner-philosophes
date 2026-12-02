package fr.philo.tableau;

import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@RestController
public class Parties {

    static final int MONITEUR = 8070;
    static final Map<String, Integer> PHILOSOPHES = Map.of("p1", 8101, "p2", 8201, "p3", 8301, "p33", 8401);
    static final List<String> PARTIES = List.of("p1", "p2", "p31", "p32", "p33", "p5");

    private final RestClient http;
    private String active = "";

    public Parties() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(1000);
        f.setReadTimeout(5000);
        this.http = RestClient.builder().requestFactory(f).build();
    }

    @GetMapping("/api/parties")
    public synchronized Map<String, Object> etat() {
        return Map.of("active", active, "erreurs", List.of());
    }

    @PostMapping("/api/parties/{cle}/lancer")
    public synchronized Map<String, Object> lancer(@PathVariable String cle) {
        if (!PARTIES.contains(cle)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        List<Integer> erreurs = Collections.synchronizedList(new ArrayList<>());
        pauseGenerale(erreurs);
        if (!cle.equals("p5")) appeler(MONITEUR, "/api/reset", erreurs);
        switch (cle) {
            case "p2" -> appeler(8090, "/api/reset", erreurs);
            case "p31" -> appeler(8091, "/api/reset?verrou=false", erreurs);
            case "p32" -> appeler(8091, "/api/reset?verrou=true", erreurs);
            default -> { }
        }
        String groupe = cle.equals("p31") || cle.equals("p32") ? "p3" : cle;
        if (PHILOSOPHES.containsKey(groupe)) ports(groupe).parallelStream().forEach(p -> appeler(p, "/api/activer", erreurs));
        active = erreurs.isEmpty() ? cle : "";
        return Map.of("active", active, "erreurs", erreurs);
    }

    @PostMapping("/api/parties/arreter")
    public synchronized Map<String, Object> arreter() {
        List<Integer> erreurs = Collections.synchronizedList(new ArrayList<>());
        pauseGenerale(erreurs);
        active = "";
        return Map.of("active", active, "erreurs", erreurs);
    }

    private void pauseGenerale(List<Integer> erreurs) {
        PHILOSOPHES.keySet().stream().flatMap(g -> ports(g).stream()).toList()
                .parallelStream().forEach(p -> appeler(p, "/api/desactiver", erreurs));
    }

    private static List<Integer> ports(String groupe) {
        return IntStream.range(0, 5).mapToObj(i -> PHILOSOPHES.get(groupe) + i).toList();
    }

    private void appeler(int port, String chemin, List<Integer> erreurs) {
        try {
            http.post().uri("http://127.0.0.1:" + port + chemin).retrieve().toBodilessEntity();
        } catch (Exception e) {
            erreurs.add(port);
        }
    }
}
