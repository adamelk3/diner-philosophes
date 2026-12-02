package fr.philo.partie1.monitor;

import fr.philo.commun.PhiloEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class Historique {

    private Historique() {
    }

    public record Philosophe(String id, String etat, int repas, long lamport) {
    }

    public record Resultat(List<Philosophe> philosophes, List<String> violations, int maxMangeursSimultanes,
                           List<PhiloEvent> derniersEvenements) {
    }

    public static Resultat analyser(List<PhiloEvent> recus) {
        List<PhiloEvent> tries = new ArrayList<>(recus);
        tries.sort(Comparator.comparingLong(PhiloEvent::lamport).thenComparing(PhiloEvent::philosophe));

        Map<String, String> etat = new TreeMap<>();
        Map<String, Integer> repas = new HashMap<>();
        Map<String, Long> lamport = new HashMap<>();
        Map<Integer, String> enUsage = new HashMap<>();
        List<String> violations = new ArrayList<>();
        int mangeurs = 0;
        int max = 0;

        for (PhiloEvent e : tries) {
            String p = e.philosophe();
            lamport.put(p, e.lamport());
            switch (e.type()) {
                case PhiloEvent.HUNGRY -> etat.put(p, "AFFAME");
                case PhiloEvent.EATING -> {
                    for (int f : e.fourchettes()) {
                        String autre = enUsage.put(f, p);
                        if (autre != null && !autre.equals(p)) {
                            violations.add("L=" + e.lamport() + " : F" + f + " utilisee par " + autre + " et " + p);
                        }
                    }
                    etat.put(p, "MANGE");
                    max = Math.max(max, ++mangeurs);
                }
                case PhiloEvent.DONE -> {
                    if ("MANGE".equals(etat.get(p))) {
                        mangeurs--;
                        repas.merge(p, 1, Integer::sum);
                    }
                    enUsage.values().removeIf(p::equals);
                    etat.put(p, "PENSE");
                }
                default -> { }
            }
        }

        List<Philosophe> philosophes = new ArrayList<>();
        etat.forEach((p, s) -> philosophes.add(new Philosophe(p, s, repas.getOrDefault(p, 0), lamport.get(p))));
        List<PhiloEvent> derniers = tries.subList(Math.max(0, tries.size() - 30), tries.size());
        return new Resultat(philosophes, violations, max, List.copyOf(derniers));
    }
}
