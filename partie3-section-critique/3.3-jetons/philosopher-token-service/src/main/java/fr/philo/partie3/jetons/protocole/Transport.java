package fr.philo.partie3.jetons.protocole;

public interface Transport {

    void envoyerDemande(int vers, Messages.Demande d);

    void envoyerLiberation(int vers, Messages.Liberation l);

    void envoyerJeton(int vers, Messages.Jeton j);
}
