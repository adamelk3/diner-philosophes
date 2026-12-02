package fr.philo.partie3.jetons.protocole;

import java.util.Comparator;
import java.util.List;

public final class Messages {

    private Messages() {
    }

    public record Demande(int de, long ts, List<Integer> fourchettes) {
    }

    public record Liberation(int de, long ts, long horloge) {
    }

    public record Jeton(int de, int fourchette, long generation, long horloge) {
    }

    public static final Comparator<Demande> PRIORITE = Comparator.comparingLong(Demande::ts).thenComparingInt(Demande::de);
}
