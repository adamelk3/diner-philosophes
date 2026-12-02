package fr.philo.partie5.master;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public record Graphe(int n, int[] src, int[] dst) {

    public static Graphe aleatoire(int n, int m, long graine) {
        Random r = new Random(graine);
        int[] src = new int[m], dst = new int[m];
        for (int i = 0; i < m; i++) {
            src[i] = r.nextInt(n);
            dst[i] = r.nextInt(n);
        }
        return new Graphe(n, src, dst);
    }

    public int nbArcs() {
        return src.length;
    }

    public int[][] degresSequentiels() {
        int[][] d = new int[2][n];
        for (int i = 0; i < src.length; i++) {
            d[0][src[i]]++;
            d[1][dst[i]]++;
        }
        return d;
    }

    public List<List<Integer>> successeurs() {
        List<List<Integer>> adj = new ArrayList<>(n);
        for (int v = 0; v < n; v++) adj.add(new ArrayList<>());
        for (int i = 0; i < src.length; i++) adj.get(src[i]).add(dst[i]);
        return adj;
    }

    public boolean accessibleSequentiel(int s, int t) {
        List<List<Integer>> adj = successeurs();
        boolean[] vu = new boolean[n];
        ArrayDeque<Integer> file = new ArrayDeque<>();
        vu[s] = true;
        file.add(s);
        while (!file.isEmpty()) {
            int v = file.poll();
            if (v == t) return true;
            for (int w : adj.get(v)) {
                if (!vu[w]) {
                    vu[w] = true;
                    file.add(w);
                }
            }
        }
        return false;
    }
}
