package fr.philo.commun;

public class Cycle {

    public interface Tour {
        void executer() throws InterruptedException;
    }

    private Thread fil;

    public synchronized void demarrer(String nom, Tour tour) {
        if (fil != null) return;
        fil = new Thread(() -> {
            try {
                while (courant()) {
                    try {
                        tour.executer();
                    } catch (RuntimeException e) {
                        if (courant()) Thread.sleep(1000);
                    }
                }
            } catch (InterruptedException fin) {
            }
        }, nom);
        fil.setDaemon(true);
        fil.start();
    }

    public void verifier() throws InterruptedException {
        if (!courant()) throw new InterruptedException("boucle arretee");
    }

    private synchronized boolean courant() {
        return fil == Thread.currentThread();
    }

    public void arreter() throws InterruptedException {
        Thread f;
        synchronized (this) {
            f = fil;
            fil = null;
        }
        if (f != null) {
            f.interrupt();
            f.join(3000);
        }
    }

    public synchronized boolean actif() {
        return fil != null;
    }
}
