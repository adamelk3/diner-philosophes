package fr.philo.partie4.integration;

import fr.philo.partie3.jetons.protocole.NoeudPhilosophe.Etat;
import fr.philo.partie4.Cluster;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntegrationTest {

    static Cluster cluster;

    @BeforeAll
    static void demarrer() throws Exception {
        cluster = new Cluster(5);
    }

    @AfterAll
    static void arreter() {
        cluster.close();
    }

    @Test
    void diffusionTransfertDesJetonsEtRepas() throws Exception {
        cluster.faim(0, 2000);
        List<Integer> fourchettes = cluster.etat(0).maDemande().fourchettes();
        int autre = fourchettes.get(0) == 0 ? fourchettes.get(1) : fourchettes.get(0);

        Cluster.attendre("diffusion de la demande", 5000, () -> {
            for (int j = 1; j < 5; j++) {
                if (cluster.etat(j).file().stream().noneMatch(d -> d.de() == 0)) return false;
            }
            return true;
        });

        Cluster.attendre("P0 mange", 5000, () -> cluster.etat(0).etat() == Etat.MANGE);
        assertTrue(cluster.etat(0).jetons().containsAll(fourchettes));
        assertFalse(cluster.etat(autre).jetons().contains(autre), "le jeton T" + autre + " a quitte P" + autre);

        Cluster.attendre("fin du repas", 5000, () -> cluster.etat(0).etat() == Etat.PENSE);
        Cluster.attendre("liberation recue", 5000, () -> cluster.etat(autre).file().isEmpty());
    }

    @Test
    void coordinationTousOntFaimEnMemeTemps() throws Exception {
        int avant = cluster.tousLesRepas().size();
        for (int i = 0; i < 5; i++) cluster.faim(i, 100);
        Cluster.attendre("tout le monde a mange", 15000, () -> cluster.tousLesRepas().size() == avant + 5);
        for (int i = 0; i < 5; i++) assertEquals(Etat.PENSE, cluster.etat(i).etat());
        Cluster.verifierAucunChevauchement(cluster.tousLesRepas());
        Cluster.attendre("un jeton par fourchette, ni perdu ni duplique", 5000, () -> {
            int jetons = 0;
            for (int i = 0; i < 5; i++) jetons += cluster.etat(i).jetons().size();
            assertTrue(jetons <= 5, "jeton duplique");
            return jetons == 5;
        });
    }
}
