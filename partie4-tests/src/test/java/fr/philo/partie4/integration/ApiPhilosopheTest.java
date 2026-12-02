package fr.philo.partie4.integration;

import fr.philo.partie3.jetons.service.PhiloJetonsApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = PhiloJetonsApplication.class, properties = {
        "server.port=0", "philo.id=0", "philo.actif=false", "philo.monitor-url=",
        "philo.pairs=http://localhost:1,http://localhost:2,http://localhost:3"})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ApiPhilosopheTest {

    @Autowired
    MockMvc mvc;

    private void envoyer(String chemin, String json, int attendu) throws Exception {
        mvc.perform(post(chemin).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().is(attendu));
    }

    @Test
    void uneDemandeRecueEstMemoriseeEtLeJetonEstCede() throws Exception {
        envoyer("/api/protocole/demande", "{\"de\":2,\"ts\":5,\"fourchettes\":[0,2]}", 200);
        mvc.perform(get("/api/etat"))
                .andExpect(jsonPath("$.file[0].de").value(2))
                .andExpect(jsonPath("$.horloge").value(7))
                .andExpect(jsonPath("$.jetons").isEmpty());
    }

    @Test
    void lesMessagesInvalidesSontRefusesAvecUneErreur400() throws Exception {
        envoyer("/api/protocole/demande", "{\"de\":1,\"ts\":1,\"fourchettes\":[1,1]}", 400);
        envoyer("/api/protocole/demande", "{\"de\":9,\"ts\":1,\"fourchettes\":[1,2]}", 400);
        envoyer("/api/protocole/jeton", "{\"de\":1,\"fourchette\":7,\"generation\":1,\"horloge\":1}", 400);
        envoyer("/api/protocole/demande", "pas du json", 400);
    }

    @Test
    void avoirFaimPendantUnRepasEstRefuseAvecUneErreur409() throws Exception {
        mvc.perform(post("/api/faim")).andExpect(status().isOk());
        mvc.perform(get("/api/etat")).andExpect(jsonPath("$.etat").value("AFFAME"));
        mvc.perform(post("/api/faim")).andExpect(status().isConflict());
    }
}
