package fr.philo.partie3.verrou;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SectionCritiqueTest {

    static boolean[] demandesSimultanees(Fourchettes f) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch depart = new CountDownLatch(1);
        Future<Boolean> p0 = pool.submit(() -> { depart.await(); return f.acquerir(0); });
        Future<Boolean> p1 = pool.submit(() -> { depart.await(); return f.acquerir(1); });
        depart.countDown();
        boolean[] r = {p0.get(), p1.get()};
        pool.shutdown();
        return r;
    }

    @Test
    void sansVerrouLesDeuxObtiennentF1() throws Exception {
        boolean[] r = demandesSimultanees(new Fourchettes(5, false, 50));
        assertTrue(r[0] && r[1], "3.1 : la verification et la reservation ne sont pas atomiques");
    }

    @Test
    void avecVerrouUnSeulObtientF1() throws Exception {
        Fourchettes f = new Fourchettes(5, true, 50);
        boolean[] r = demandesSimultanees(f);
        assertTrue(r[0] ^ r[1], "3.2 : exactement un des deux est servi");
        assertEquals(1, f.accords());
        assertEquals(1, f.refus());
    }

    @Test
    void liberationEtRemiseAZero() {
        Fourchettes f = new Fourchettes(5, true, 0);
        assertTrue(f.acquerir(0));
        assertFalse(f.acquerir(1), "F1 est prise par P0");
        f.liberer(0);
        assertTrue(f.acquerir(1));
        f.reinitialiser(false);
        assertEquals("sans verrou", f.mode());
        assertEquals(0, f.accords());
        for (Integer d : f.etat()) assertEquals(null, d);
    }
}
