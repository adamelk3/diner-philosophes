package fr.philo.partie3.verrou;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class Fourchettes {

    private final Integer[] detenteur;
    private final long latenceMs;
    private final ReentrantLock verrou = new ReentrantLock();
    private final AtomicInteger accords = new AtomicInteger();
    private final AtomicInteger refus = new AtomicInteger();
    private volatile boolean avecVerrou;

    public Fourchettes(int n, boolean avecVerrou, long latenceMs) {
        this.detenteur = new Integer[n];
        this.avecVerrou = avecVerrou;
        this.latenceMs = latenceMs;
    }

    public boolean acquerir(int i) {
        boolean v = avecVerrou;
        if (v) verrou.lock();
        try {
            int a = i, b = (i + 1) % detenteur.length;
            if (detenteur[a] != null || detenteur[b] != null) {
                refus.incrementAndGet();
                return false;
            }
            pause();
            detenteur[a] = i;
            detenteur[b] = i;
            accords.incrementAndGet();
            return true;
        } finally {
            if (v) verrou.unlock();
        }
    }

    public void liberer(int i) {
        boolean v = avecVerrou;
        if (v) verrou.lock();
        try {
            for (int f = 0; f < detenteur.length; f++) {
                if (Integer.valueOf(i).equals(detenteur[f])) detenteur[f] = null;
            }
        } finally {
            if (v) verrou.unlock();
        }
    }

    public void reinitialiser(boolean avecVerrou) {
        verrou.lock();
        try {
            this.avecVerrou = avecVerrou;
            Arrays.fill(detenteur, null);
            accords.set(0);
            refus.set(0);
        } finally {
            verrou.unlock();
        }
    }

    public String mode() {
        return avecVerrou ? "avec verrou" : "sans verrou";
    }

    public Integer[] etat() {
        return detenteur.clone();
    }

    public int accords() {
        return accords.get();
    }

    public int refus() {
        return refus.get();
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
