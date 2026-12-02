package fr.philo.partie3.jetons.service;

import fr.philo.partie3.jetons.protocole.Messages;
import fr.philo.partie3.jetons.protocole.Transport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class HttpTransport implements Transport {

    private static final Logger log = LoggerFactory.getLogger(HttpTransport.class);

    private final List<String> pairs;
    private final RestClient client;
    private final ScheduledExecutorService envois = Executors.newScheduledThreadPool(4);

    public HttpTransport(List<String> pairs, int delaiMaxMs) {
        this.pairs = pairs;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(delaiMaxMs);
        f.setReadTimeout(delaiMaxMs);
        this.client = RestClient.builder().requestFactory(f).build();
    }

    public void envoyerDemande(int vers, Messages.Demande d) {
        envoyer(vers, "demande", d);
    }

    public void envoyerLiberation(int vers, Messages.Liberation l) {
        envoyer(vers, "liberation", l);
    }

    public void envoyerJeton(int vers, Messages.Jeton j) {
        envoyer(vers, "jeton", j);
    }

    private void envoyer(int vers, String type, Object message) {
        log.info("-> P{} {} {}", vers, type, message);
        envois.execute(() -> essayer(pairs.get(vers) + "/api/protocole/" + type, message));
    }

    private void essayer(String url, Object message) {
        try {
            client.post().uri(url).contentType(MediaType.APPLICATION_JSON).body(message).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException e) {
            log.warn("Message refuse par {} : {}", url, message);
        } catch (Exception e) {
            if (!envois.isShutdown()) envois.schedule(() -> essayer(url, message), 200, TimeUnit.MILLISECONDS);
        }
    }

    public void arreter() {
        envois.shutdownNow();
    }
}
