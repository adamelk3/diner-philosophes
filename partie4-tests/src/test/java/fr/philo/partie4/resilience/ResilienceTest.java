package fr.philo.partie4.resilience;

import fr.philo.partie3.jetons.protocole.NoeudPhilosophe.Etat;
import fr.philo.partie4.Cluster;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResilienceTest {

    static void unRepasChacun(Cluster c, long delaiMs) throws Exception {
        int avant = c.tousLesRepas().size();
        for (int i = 0; i < c.taille(); i++) c.faim(i, 50);
        Cluster.attendre("un repas chacun", delaiMs, () -> c.tousLesRepas().size() == avant + c.taille());
        Cluster.verifierAucunChevauchement(c.tousLesRepas());
    }

    @Test
    void delaisDeReponse() throws Exception {
        try (Cluster c = new Cluster(4, 200)) {
            for (int i = 0; i < 4; i++) c.pannes(i).latenceMs = 400;
            unRepasChacun(c, 30000);
            Cluster.attendre("4 jetons, ni perdus ni dupliques", 10000, () -> {
                int jetons = 0;
                for (int i = 0; i < 4; i++) jetons += c.etat(i).jetons().size();
                assertTrue(jetons <= 4, "jeton duplique");
                return jetons == 4;
            });
        }
    }

    @Test
    void interruptionsDeCommunication() throws Exception {
        try (Cluster c = new Cluster(4)) {
            for (int i = 0; i < 4; i++) c.pannes(i).tauxRejet = 0.4;
            unRepasChacun(c, 30000);
            unRepasChacun(c, 30000);
        }
    }

    @Test
    void philosopheIndisponiblePuisRedemarre() throws Exception {
        try (Cluster c = new Cluster(4)) {
            c.arreter(3);
            for (int i = 0; i < 3; i++) c.faim(i, 50);
            Thread.sleep(1000);
            c.demarrer(3);
            Cluster.attendre("P0, P1, P2 ont mange", 20000, () -> c.tousLesRepas().size() == 3);
            for (int i = 0; i < 4; i++) assertEquals(Etat.PENSE, c.etat(i).etat());
            unRepasChacun(c, 20000);
        }
    }
}
