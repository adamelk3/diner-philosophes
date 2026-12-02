package fr.philo.partie2.superviseur;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FaillesSuperviseurNaifTest {

    @Test
    void interblocage() throws Exception {
        int n = 5;
        SuperviseurNaif s = new SuperviseurNaif(n, 0);
        CyclicBarrier tousOntLeurGauche = new CyclicBarrier(n);
        AtomicInteger repas = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(n);
        for (int i = 0; i < n; i++) {
            int gauche = i, droite = (i + 1) % n;
            pool.submit(() -> {
                s.prendre(gauche, "P" + gauche);
                tousOntLeurGauche.await();
                long fin = System.currentTimeMillis() + 1000;
                while (System.currentTimeMillis() < fin) {
                    if (s.disponible(droite) && s.prendre(droite, "P" + gauche)) {
                        repas.incrementAndGet();
                        return null;
                    }
                    Thread.sleep(10);
                }
                return null;
            });
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        assertEquals(0, repas.get(), "personne ne peut manger : attente circulaire");
        assertFalse(s.etat().contains("libre"), "chaque fourchette est tenue par un philosophe qui attend");
    }

    @Test
    void liberationParUnAutre() {
        SuperviseurNaif s = new SuperviseurNaif(5, 0);
        assertTrue(s.prendre(1, "P1"));
        s.liberer(1, "P2");
        assertTrue(s.prendre(1, "P0"), "F1 est donnee a P0 alors que P1 l'utilise encore");
    }

    @Test
    void accaparement() {
        SuperviseurNaif s = new SuperviseurNaif(5, 0);
        for (int f = 0; f < 5; f++) assertTrue(s.prendre(f, "P0"));
        assertFalse(s.prendre(3, "P3"), "P3 ne pourra jamais manger");
    }

    @Test
    void reponsePerimee() {
        SuperviseurNaif s = new SuperviseurNaif(5, 0);
        assertTrue(s.disponible(2), "P1 apprend que F2 est libre");
        assertTrue(s.prendre(2, "P2"), "entre-temps P2 la prend");
        assertFalse(s.prendre(2, "P1"), "la demande de P1, faite sur une information perimee, echoue");
    }

    @Test
    void courseCritique() throws Exception {
        SuperviseurNaif s = new SuperviseurNaif(5, 50);
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<Boolean> a = pool.submit(() -> { depart.await(); return s.prendre(1, "P0"); });
        Future<Boolean> b = pool.submit(() -> { depart.await(); return s.prendre(1, "P1"); });
        depart.countDown();
        assertTrue(a.get() && b.get(), "les deux philosophes ont obtenu F1");
        pool.shutdown();
    }

    @Test
    void perteDEtatAuRedemarrage() {
        SuperviseurNaif s = new SuperviseurNaif(5, 0);
        assertTrue(s.prendre(0, "P0"));
        SuperviseurNaif apresRedemarrage = new SuperviseurNaif(5, 0);
        assertTrue(apresRedemarrage.prendre(0, "P4"), "F0 est redonnee alors que P0 mange encore");
    }
}
