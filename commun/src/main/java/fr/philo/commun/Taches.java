package fr.philo.commun;

public final class Taches {

    private Taches() {
    }

    public record TacheDegres(int partition, int k, int n, int[] src, int[] dst) {
    }

    public record ResultatDegres(int partition, int[] noeuds, int[] sortant, int[] entrant) {
    }

    public record Partition(String job, int partition, int[] src, int[] dst) {
    }

    public record Expansion(String job, int partition, int[] frontiere) {
    }

    public record Successeurs(int[] de, int[] vers) {
    }

    public static ResultatDegres calculerDegres(TacheDegres t) {
        int taille = (t.n() - t.partition() + t.k() - 1) / t.k();
        int[] noeuds = new int[taille], sortant = new int[taille], entrant = new int[taille];
        for (int i = 0; i < taille; i++) noeuds[i] = t.partition() + i * t.k();
        for (int i = 0; i < t.src().length; i++) {
            if (t.src()[i] % t.k() == t.partition()) sortant[t.src()[i] / t.k()]++;
            if (t.dst()[i] % t.k() == t.partition()) entrant[t.dst()[i] / t.k()]++;
        }
        return new ResultatDegres(t.partition(), noeuds, sortant, entrant);
    }
}
