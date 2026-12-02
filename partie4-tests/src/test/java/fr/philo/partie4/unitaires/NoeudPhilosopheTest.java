package fr.philo.partie4.unitaires;

import fr.philo.partie3.jetons.protocole.Messages.Demande;
import fr.philo.partie3.jetons.protocole.Messages.Jeton;
import fr.philo.partie3.jetons.protocole.Messages.Liberation;
import fr.philo.partie3.jetons.protocole.NoeudPhilosophe;
import fr.philo.partie3.jetons.protocole.NoeudPhilosophe.Etat;
import fr.philo.partie3.jetons.protocole.Transport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NoeudPhilosopheTest {

    static final int N = 5;
    Transport transport;
    Random hasard;

    @BeforeEach
    void preparer() {
        transport = mock(Transport.class);
        hasard = mock(Random.class);
        when(hasard.nextInt(anyInt())).thenReturn(0);
    }

    NoeudPhilosophe philosophe(int id) {
        return new NoeudPhilosophe(id, N, transport, hasard);
    }

    @Test
    void laDemandeEstHorodateeEtDiffuseeATousLesAutres() {
        Demande d = philosophe(0).avoirFaim();
        assertEquals(new Demande(0, 1, List.of(0, 1)), d);
        for (int j = 1; j < N; j++) verify(transport).envoyerDemande(j, d);
        verify(transport, times(N - 1)).envoyerDemande(anyInt(), any());
    }

    @Test
    void lHorlogeDeLamportAvanceALaReception() {
        NoeudPhilosophe p = philosophe(0);
        p.recevoirDemande(new Demande(3, 10, List.of(3, 4)));
        assertEquals(11, p.getHorloge());
        assertTrue(p.avoirFaim().ts() > 10, "une demande faite apres en avoir recu une a un ts plus grand");
    }

    @Test
    void laDemandeEstMemoriseeDansLaFile() {
        NoeudPhilosophe p = philosophe(0);
        Demande d = new Demande(3, 5, List.of(3, 4));
        p.recevoirDemande(d);
        assertEquals(List.of(d), p.instantane().file());
    }

    @Test
    void uneDemandeDejaSatisfaiteEstIgnoree() {
        NoeudPhilosophe p = philosophe(1);
        p.recevoirLiberation(new Liberation(0, 4, 6));
        p.recevoirDemande(new Demande(0, 4, List.of(0, 1)));
        assertTrue(p.instantane().file().isEmpty());
        verify(transport, never()).envoyerJeton(anyInt(), any());
    }

    @Test
    void unPhilosopheQuiPenseCedeSonJetonAuDemandeur() {
        NoeudPhilosophe p1 = philosophe(1);
        p1.recevoirDemande(new Demande(0, 1, List.of(0, 1)));
        verify(transport).envoyerJeton(eq(0), any(Jeton.class));
        assertTrue(p1.getJetons().isEmpty());
    }

    @Test
    void laDemandeLaPlusAncienneGardeLeJeton() {
        NoeudPhilosophe p1 = philosophe(1);
        p1.avoirFaim();
        p1.recevoirDemande(new Demande(0, 5, List.of(0, 1)));
        verify(transport, never()).envoyerJeton(anyInt(), any());
        assertEquals(List.of(1), p1.getJetons());
    }

    @Test
    void aHorodatageEgalLePlusPetitIdentifiantPasseEnPremier() {
        NoeudPhilosophe p1 = philosophe(1);
        p1.avoirFaim();
        p1.recevoirDemande(new Demande(0, 1, List.of(0, 1)));
        verify(transport).envoyerJeton(eq(0), any(Jeton.class));
    }

    @Test
    void unJetonRecuEnDoubleNEstPasDuplique() {
        NoeudPhilosophe p0 = philosophe(0);
        Jeton j = new Jeton(1, 1, 1, 2);
        p0.recevoirJeton(j);
        p0.recevoirJeton(j);
        assertEquals(List.of(0, 1), p0.getJetons());
    }

    @Test
    void chaqueTransfertAugmenteLaGeneration() {
        NoeudPhilosophe p1 = philosophe(1);
        p1.recevoirDemande(new Demande(0, 1, List.of(0, 1)));
        verify(transport).envoyerJeton(eq(0), eq(new Jeton(1, 1, 1, 3)));
    }

    @Test
    void ilMangeQuandIlADeuxJetons() {
        NoeudPhilosophe p0 = philosophe(0);
        p0.avoirFaim();
        assertEquals(Etat.AFFAME, p0.getEtat());
        p0.recevoirJeton(new Jeton(1, 1, 1, 2));
        assertEquals(Etat.MANGE, p0.getEtat());
    }

    @Test
    void unJetonUtilisePourMangerNEstPasCede() {
        NoeudPhilosophe p0 = philosophe(0);
        p0.avoirFaim();
        p0.recevoirJeton(new Jeton(1, 1, 1, 2));
        p0.recevoirDemande(new Demande(4, 1, List.of(4, 0)));
        verify(transport, never()).envoyerJeton(anyInt(), any());
        p0.finirDeManger();
        verify(transport).envoyerJeton(eq(4), any(Jeton.class));
    }

    @Test
    void laFinDuRepasDiffuseUneLiberation() {
        NoeudPhilosophe p0 = philosophe(0);
        p0.avoirFaim();
        p0.recevoirJeton(new Jeton(1, 1, 1, 2));
        p0.finirDeManger();
        verify(transport, times(N - 1)).envoyerLiberation(anyInt(), any(Liberation.class));
        assertEquals(Etat.PENSE, p0.getEtat());
        assertEquals(1, p0.instantane().repas());
    }

    @Test
    void uneLiberationRetireLaDemandeDeLaFile() {
        NoeudPhilosophe p0 = philosophe(0);
        p0.recevoirDemande(new Demande(3, 2, List.of(3, 4)));
        p0.recevoirLiberation(new Liberation(3, 2, 5));
        assertTrue(p0.instantane().file().isEmpty());
    }

    @Test
    void avoirFaimDeuxFoisEstRefuse() {
        NoeudPhilosophe p0 = philosophe(0);
        p0.avoirFaim();
        assertThrows(IllegalStateException.class, p0::avoirFaim);
    }

    @Test
    void finirSansMangerEstRefuse() {
        assertThrows(IllegalStateException.class, philosophe(0)::finirDeManger);
    }

    @Test
    void lesMessagesInvalidesSontRefusesSansChangerLEtat() {
        NoeudPhilosophe p0 = philosophe(0);
        assertThrows(IllegalArgumentException.class, () -> p0.recevoirDemande(new Demande(9, 1, List.of(1, 2))));
        assertThrows(IllegalArgumentException.class, () -> p0.recevoirDemande(new Demande(1, 1, List.of(1, 1))));
        assertThrows(IllegalArgumentException.class, () -> p0.recevoirJeton(new Jeton(1, 7, 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> p0.recevoirJeton(new Jeton(0, 0, 1, 1)));
        assertEquals(List.of(0), p0.getJetons());
        assertTrue(p0.instantane().file().isEmpty());
    }

    @Test
    void configurationInvalide() {
        assertThrows(IllegalArgumentException.class, () -> new NoeudPhilosophe(5, 5, transport, hasard));
        assertThrows(IllegalArgumentException.class, () -> new NoeudPhilosophe(0, 1, transport, hasard));
    }
}
