package fr.philo.partie3.jetons;

import fr.philo.partie3.jetons.protocole.Messages;
import fr.philo.partie3.jetons.protocole.NoeudPhilosophe;
import fr.philo.partie3.jetons.protocole.NoeudPhilosophe.Etat;
import fr.philo.partie3.jetons.protocole.Transport;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TraceSimultaneeTest {

    record Message(int vers, Object contenu) {
    }

    @Test
    void cinqPhilosophesOntFaimEnMemeTemps() throws Exception {
        int n = 5;
        Queue<Message> reseau = new ArrayDeque<>();
        List<String> trace = new ArrayList<>();
        List<NoeudPhilosophe> p = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int de = i;
            Transport t = new Transport() {
                public void envoyerDemande(int vers, Messages.Demande d) { envoyer(vers, d); }
                public void envoyerLiberation(int vers, Messages.Liberation l) { envoyer(vers, l); }
                public void envoyerJeton(int vers, Messages.Jeton j) { envoyer(vers, j); }

                void envoyer(int vers, Object m) {
                    trace.add("   P" + de + " -> P" + vers + " : " + m);
                    reseau.add(new Message(vers, m));
                }
            };
            p.add(new NoeudPhilosophe(i, n, t, new Random(i)));
        }

        for (NoeudPhilosophe x : p) {
            Messages.Demande d = x.avoirFaim();
            trace.add("P" + d.de() + " a faim : ts=" + d.ts() + " fourchettes=" + d.fourchettes());
        }

        int[] repas = new int[n];
        while (!reseau.isEmpty()) {
            Message m = reseau.poll();
            NoeudPhilosophe dest = p.get(m.vers());
            switch (m.contenu()) {
                case Messages.Demande d -> dest.recevoirDemande(d);
                case Messages.Liberation l -> dest.recevoirLiberation(l);
                case Messages.Jeton j -> dest.recevoirJeton(j);
                default -> throw new IllegalStateException();
            }
            verifierExclusionMutuelle(p);
            if (dest.getEtat() == Etat.MANGE) {
                trace.add("P" + m.vers() + " MANGE avec " + dest.instantane().maDemande().fourchettes());
                dest.finirDeManger();
                trace.add("P" + m.vers() + " a fini");
                repas[m.vers()]++;
            }
        }

        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "trace-5-philosophes.txt"), trace);
        for (int i = 0; i < n; i++) assertEquals(1, repas[i], "P" + i + " a mange exactement une fois");
        for (NoeudPhilosophe x : p) assertEquals(Etat.PENSE, x.getEtat());
        int totalJetons = p.stream().mapToInt(x -> x.getJetons().size()).sum();
        assertEquals(n, totalJetons, "aucun jeton perdu ni duplique");
    }

    private static void verifierExclusionMutuelle(List<NoeudPhilosophe> p) {
        Set<Integer> utilisees = new HashSet<>();
        for (NoeudPhilosophe x : p) {
            if (x.getEtat() == Etat.MANGE) {
                for (int f : x.instantane().maDemande().fourchettes()) {
                    assertTrue(utilisees.add(f), "F" + f + " utilisee deux fois");
                }
            }
        }
    }
}
