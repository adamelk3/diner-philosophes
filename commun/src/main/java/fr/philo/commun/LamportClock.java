package fr.philo.commun;

public class LamportClock {

    private long h;

    public synchronized long tick() {
        return ++h;
    }

    public synchronized long update(long recu) {
        h = Math.max(h, recu) + 1;
        return h;
    }

    public synchronized void reinitialiser() {
        h = 0;
    }

    public synchronized long current() {
        return h;
    }
}
