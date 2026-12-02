package fr.philo.tableau;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class LanceurTests {

    static final String MODULES = "partie2-superviseur-naif/supervisor-service,partie3-section-critique/3.1-3.2-verrou/supervisor-service,"
            + "partie3-section-critique/3.3-jetons/philosopher-token-service,partie4-tests";

    private final Path racine;
    private final List<String> sortie = new ArrayList<>();
    private boolean enCours;
    private Integer codeRetour;
    private long debut, fin;

    public LanceurTests(@Value("${tableau.racine}") String racine) {
        this.racine = Path.of(racine).toAbsolutePath().normalize();
    }

    @PostMapping("/api/tests/lancer")
    public synchronized Map<String, Object> lancer() {
        if (!enCours) {
            enCours = true;
            codeRetour = null;
            sortie.clear();
            debut = System.currentTimeMillis();
            Thread t = new Thread(this::executer, "tests");
            t.setDaemon(true);
            t.start();
        }
        return etat();
    }

    @GetMapping("/api/tests/execution")
    public synchronized Map<String, Object> etat() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("enCours", enCours);
        r.put("codeRetour", codeRetour);
        r.put("debut", debut);
        r.put("fin", fin);
        List<String> utiles = sortie.stream().filter(l -> l.contains("Tests run:") || l.contains("Running ") || l.contains("BUILD")
                || l.startsWith("ERREUR") || l.contains("Impossible")).toList();
        List<String> l = utiles.isEmpty() ? sortie : utiles;
        r.put("sortie", List.copyOf(l.subList(Math.max(0, l.size() - 40), l.size())));
        return r;
    }

    private void executer() {
        int code = -1;
        try {
            Process p = new ProcessBuilder("cmd", "/c", racine.resolve("mvnw.cmd").toString(), "-B", "test", "-pl", MODULES, "-fae", "-Dmaven.test.failure.ignore=true")
                    .directory(racine.toFile()).redirectErrorStream(true).start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = in.readLine()) != null; ) {
                    if (l.isBlank() || l.contains("Download")) continue;
                    synchronized (this) {
                        sortie.add(l.replace("[INFO] ", "").replace("[ERROR] ", "ERREUR "));
                    }
                }
            }
            code = p.waitFor();
        } catch (Exception e) {
            synchronized (this) {
                sortie.add("Impossible de lancer Maven : " + e.getMessage());
            }
        } finally {
            synchronized (this) {
                enCours = false;
                codeRetour = code;
                fin = System.currentTimeMillis();
            }
        }
    }
}
