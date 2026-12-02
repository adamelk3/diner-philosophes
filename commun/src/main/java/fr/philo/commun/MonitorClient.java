package fr.philo.commun;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MonitorClient {

    private final String philosophe;
    private final RestClient client;
    private final ExecutorService envoi = Executors.newSingleThreadExecutor();

    public MonitorClient(String philosophe, String url) {
        this.philosophe = philosophe;
        this.client = url == null || url.isBlank() ? null : RestClient.create(url);
    }

    public void envoyer(String type, long lamport, List<Integer> fourchettes) {
        if (client == null) return;
        PhiloEvent e = new PhiloEvent(philosophe, type, lamport, fourchettes);
        envoi.execute(() -> {
            try {
                client.post().uri("/api/events").contentType(MediaType.APPLICATION_JSON).body(e).retrieve().toBodilessEntity();
            } catch (Exception ignore) {
            }
        });
    }

    public void vider() {
        try {
            envoi.submit(() -> { }).get(2, TimeUnit.SECONDS);
        } catch (Exception ignore) {
        }
    }
}
