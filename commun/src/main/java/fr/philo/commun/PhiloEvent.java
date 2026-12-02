package fr.philo.commun;

import java.util.List;

public record PhiloEvent(String philosophe, String type, long lamport, List<Integer> fourchettes) {

    public static final String HUNGRY = "HUNGRY";
    public static final String EATING = "EATING";
    public static final String DONE = "DONE";
}
