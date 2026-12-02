package fr.philo.partie3.jetons.protocole;

import fr.philo.commun.LamportClock;
import fr.philo.partie3.jetons.protocole.Messages.Demande;
import fr.philo.partie3.jetons.protocole.Messages.Jeton;
import fr.philo.partie3.jetons.protocole.Messages.Liberation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

public class NoeudPhilosophe {

    public enum Etat { PENSE, AFFAME, MANGE }

    public interface Ecouteur {
        void faim(Demande d);

        void mange(Demande d, long horloge);

        void finRepas(Demande d, long horloge);
    }

    private final int id;
    private final int n;
    private final Transport transport;
    private final Random hasard;
    private final LamportClock horloge = new LamportClock();

    private final Map<Integer, Demande> file = new HashMap<>();
    private final long[] dernierTsTermine;
    private final long[] generation;
    private final TreeSet<Integer> jetons = new TreeSet<>();

    private Etat etat = Etat.PENSE;
    private Demande maDemande;
    private int repas;
    private Ecouteur ecouteur;

    public NoeudPhilosophe(int id, int n, Transport transport, Random hasard) {
        if (n < 2 || id < 0 || id >= n) throw new IllegalArgumentException("Philosophe " + id + " sur " + n + " invalide");
        this.id = id;
        this.n = n;
        this.transport = transport;
        this.hasard = hasard;
        this.dernierTsTermine = new long[n];
        this.generation = new long[n];
        this.jetons.add(id);
    }

    public void setEcouteur(Ecouteur ecouteur) {
        this.ecouteur = ecouteur;
    }

    public synchronized Demande avoirFaim() {
        if (etat != Etat.PENSE) throw new IllegalStateException("P" + id + " n'est pas en train de penser");
        int autre = (id + 1 + hasard.nextInt(n - 1)) % n;
        maDemande = new Demande(id, horloge.tick(), List.of(Math.min(id, autre), Math.max(id, autre)));
        file.put(id, maDemande);
        etat = Etat.AFFAME;
        if (ecouteur != null) ecouteur.faim(maDemande);
        diffuserDemande();
        transfererJetons();
        essayerDeManger();
        return maDemande;
    }

    public synchronized void retransmettre() {
        if (etat == Etat.AFFAME) diffuserDemande();
    }

    public synchronized void finirDeManger() {
        if (etat != Etat.MANGE) throw new IllegalStateException("P" + id + " ne mange pas");
        Demande d = maDemande;
        long h = horloge.tick();
        etat = Etat.PENSE;
        repas++;
        file.remove(id);
        dernierTsTermine[id] = d.ts();
        maDemande = null;
        for (int j = 0; j < n; j++) {
            if (j != id) transport.envoyerLiberation(j, new Liberation(id, d.ts(), h));
        }
        if (ecouteur != null) ecouteur.finRepas(d, h);
        transfererJetons();
    }

    public synchronized void recevoirDemande(Demande d) {
        verifierEmetteur(d.de());
        if (d.fourchettes() == null || d.fourchettes().size() != 2 || d.fourchettes().get(0).equals(d.fourchettes().get(1))) {
            throw new IllegalArgumentException("Une demande porte sur deux fourchettes differentes");
        }
        d.fourchettes().forEach(this::verifierFourchette);
        horloge.update(d.ts());
        Demande connue = file.get(d.de());
        if (d.ts() <= dernierTsTermine[d.de()] || (connue != null && connue.ts() >= d.ts())) {
            return;
        }
        file.put(d.de(), d);
        transfererJetons();
    }

    public synchronized void recevoirLiberation(Liberation l) {
        verifierEmetteur(l.de());
        horloge.update(l.horloge());
        dernierTsTermine[l.de()] = Math.max(dernierTsTermine[l.de()], l.ts());
        Demande connue = file.get(l.de());
        if (connue != null && connue.ts() <= l.ts()) file.remove(l.de());
        transfererJetons();
    }

    public synchronized void recevoirJeton(Jeton j) {
        verifierEmetteur(j.de());
        verifierFourchette(j.fourchette());
        horloge.update(j.horloge());
        if (j.generation() <= generation[j.fourchette()]) {
            return;
        }
        generation[j.fourchette()] = j.generation();
        jetons.add(j.fourchette());
        transfererJetons();
        essayerDeManger();
    }

    private void transfererJetons() {
        for (int f : new ArrayList<>(jetons)) {
            if (etat == Etat.MANGE && maDemande.fourchettes().contains(f)) continue;
            Demande prioritaire = file.values().stream()
                    .filter(d -> d.fourchettes().contains(f))
                    .min(Messages.PRIORITE).orElse(null);
            if (prioritaire != null && prioritaire.de() != id) {
                jetons.remove(f);
                transport.envoyerJeton(prioritaire.de(), new Jeton(id, f, ++generation[f], horloge.tick()));
            }
        }
    }

    private void essayerDeManger() {
        if (etat == Etat.AFFAME && jetons.containsAll(maDemande.fourchettes())) {
            etat = Etat.MANGE;
            if (ecouteur != null) ecouteur.mange(maDemande, horloge.tick());
        }
    }

    private void diffuserDemande() {
        for (int j = 0; j < n; j++) {
            if (j != id) transport.envoyerDemande(j, maDemande);
        }
    }

    private void verifierEmetteur(int p) {
        if (p < 0 || p >= n || p == id) throw new IllegalArgumentException("Emetteur invalide : " + p);
    }

    private void verifierFourchette(int f) {
        if (f < 0 || f >= n) throw new IllegalArgumentException("Fourchette inconnue : " + f);
    }

    public record Instantane(int id, Etat etat, long horloge, List<Integer> jetons, Demande maDemande,
                             List<Demande> file, int repas) {
    }

    public synchronized Instantane instantane() {
        List<Demande> triee = new ArrayList<>(file.values());
        triee.sort(Messages.PRIORITE);
        return new Instantane(id, etat, horloge.current(), List.copyOf(jetons), maDemande, triee, repas);
    }

    public synchronized Etat getEtat() {
        return etat;
    }

    public synchronized List<Integer> getJetons() {
        return List.copyOf(jetons);
    }

    public synchronized long getHorloge() {
        return horloge.current();
    }
}
