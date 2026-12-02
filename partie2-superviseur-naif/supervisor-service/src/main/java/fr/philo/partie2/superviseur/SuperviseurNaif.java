package fr.philo.partie2.superviseur;

import java.util.Arrays;
import java.util.List;

public class SuperviseurNaif {

    private final String[] detenteur;
    private final long latenceMs;

    public SuperviseurNaif(int nbFourchettes, long latenceMs) {
        this.detenteur = new String[nbFourchettes];
        this.latenceMs = latenceMs;
    }

    public boolean disponible(int f) {
        return detenteur[f] == null;
    }

    public boolean prendre(int f, String philo) {
        if (detenteur[f] != null) return false;
        pause();
        detenteur[f] = philo;
        return true;
    }

    public void liberer(int f, String philo) {
        detenteur[f] = null;
    }

    public void reinitialiser() {
        Arrays.fill(detenteur, null);
    }

    public List<String> etat() {
        return Arrays.stream(detenteur).map(d -> d == null ? "libre" : d).toList();
    }

    private void pause() {
        if (latenceMs <= 0) return;
        try {
            Thread.sleep(latenceMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
