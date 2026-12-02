package fr.philo.tableau;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@SpringBootApplication
@RestController
public class TableauApplication {

    public record Service(String partie, String nom, int port) {
    }

    static final List<Service> SERVICES = new ArrayList<>();

    static {
        SERVICES.add(new Service("Moniteur", "Moniteur", 8070));
        philosophes("1", 8101);
        SERVICES.add(new Service("2", "Superviseur", 8090));
        philosophes("2", 8201);
        SERVICES.add(new Service("3.1 / 3.2", "Superviseur", 8091));
        philosophes("3.1 / 3.2", 8301);
        philosophes("3.3", 8401);
        SERVICES.add(new Service("5", "Philosophe P0 (Master)", 8600));
        IntStream.range(0, 4).forEach(i -> SERVICES.add(new Service("5", "Philosophe P" + (i + 1) + " (Worker)", 8601 + i)));
    }

    private static void philosophes(String partie, int premierPort) {
        IntStream.range(0, 5).forEach(i -> SERVICES.add(new Service(partie, "Philosophe P" + i, premierPort + i)));
    }

    private final Path racine;
    private final RestClient http;

    public TableauApplication(@Value("${tableau.racine}") String racine) {
        this.racine = Path.of(racine).toAbsolutePath().normalize();
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(1000);
        f.setReadTimeout(600_000);
        this.http = RestClient.builder().requestFactory(f).build();
    }

    public static void main(String[] args) {
        SpringApplication.run(TableauApplication.class, args);
    }

    @GetMapping("/api/services")
    public List<Map<String, Object>> services() {
        return SERVICES.parallelStream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("partie", s.partie());
            m.put("nom", s.nom());
            m.put("port", s.port());
            m.put("enLigne", ouvert(s.port()));
            return m;
        }).toList();
    }

    static boolean ouvert(int port) {
        for (int essai = 0; essai < 2; essai++) {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress("127.0.0.1", port), 2000);
                return true;
            } catch (Exception e) {
            }
        }
        return false;
    }

    @RequestMapping("/api/relais/{port}/**")
    public ResponseEntity<String> relais(@PathVariable int port, HttpServletRequest req) {
        if (SERVICES.stream().noneMatch(s -> s.port() == port)) return ResponseEntity.notFound().build();
        String chemin = req.getRequestURI().substring(("/api/relais/" + port).length());
        String url = "http://127.0.0.1:" + port + chemin + (req.getQueryString() == null ? "" : "?" + req.getQueryString());
        int essais = req.getMethod().equals("GET") ? 2 : 1;
        for (int i = 1; ; i++) {
            try {
                String corps = http.method(HttpMethod.valueOf(req.getMethod())).uri(url).retrieve().body(String.class);
                return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(corps == null ? "null" : corps);
            } catch (RestClientResponseException e) {
                return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAsString());
            } catch (Exception e) {
                if (i >= essais) return ResponseEntity.status(503).body("service injoignable");
            }
        }
    }

    @GetMapping("/api/tests")
    public Map<String, Object> tests() throws Exception {
        List<Map<String, Object>> cas = new ArrayList<>();
        long derniere = 0;
        for (String dossier : List.of("partie2-superviseur-naif/supervisor-service", "partie3-section-critique/3.1-3.2-verrou/supervisor-service",
                "partie3-section-critique/3.3-jetons/philosopher-token-service", "partie4-tests")) {
            File[] rapports = racine.resolve(dossier).resolve("target/surefire-reports").toFile().listFiles((d, n) -> n.startsWith("TEST-") && n.endsWith(".xml"));
            if (rapports == null) continue;
            for (File f : rapports) {
                derniere = Math.max(derniere, f.lastModified());
                NodeList l = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).getElementsByTagName("testcase");
                for (int i = 0; i < l.getLength(); i++) {
                    Element e = (Element) l.item(i);
                    String classe = e.getAttribute("classname");
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("classe", classe.substring(classe.lastIndexOf('.') + 1));
                    m.put("paquet", classe.substring(0, classe.lastIndexOf('.')));
                    m.put("nom", e.getAttribute("name"));
                    m.put("secondes", Double.parseDouble(e.getAttribute("time").replace(",", "")));
                    m.put("reussi", e.getElementsByTagName("failure").getLength() == 0 && e.getElementsByTagName("error").getLength() == 0);
                    cas.add(m);
                }
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("cas", cas);
        r.put("derniereExecution", derniere);
        return r;
    }
}
