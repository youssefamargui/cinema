package fr.cineresa.films;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FilmsApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void rejectsInvalidMovieAndReportsMissingMovie() throws Exception {
        mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titre":"","dureeMinutes":0,"genre":"","ageMinimum":-1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/movies/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MOVIE_NOT_FOUND"));
    }

    @Test
    void movieWithProjectionsCannotBeDeleted() throws Exception {
        String movieJson = mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titre":"Film de test","dureeMinutes":100,"genre":"Drame","ageMinimum":12}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode movie = objectMapper.readTree(movieJson);
        long movieId = movie.get("id").asLong();

        String projectionBody = """
                {
                  "filmId": %d,
                  "nomSalle": "Salle 1",
                  "dateHeure": "%s",
                  "tarifUnitaire": 12.00,
                  "placesTotales": 100
                }
                """.formatted(movieId, LocalDateTime.now().plusDays(2).withNano(0));

        mockMvc.perform(post("/projections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(projectionBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.placesRestantes").value(100))
                .andExpect(jsonPath("$.filmId").value(movieId));

        mockMvc.perform(delete("/movies/{id}", movieId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MOVIE_HAS_PROJECTIONS"))
                .andExpect(jsonPath("$.message", containsString("séances")));
    }

    @Test
    void seatAllocationIsAtomicAndReleaseIsIdempotent() throws Exception {
        long projectionId = createProjection(5);
        UUID operationId = UUID.randomUUID();
        String reserveBody = """
                {"operationId":"%s","nombrePlaces":3}
                """.formatted(operationId);

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reserveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(2));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reserveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(2));

        String releaseBody = """
                {"operationId":"%s"}
                """.formatted(operationId);
        mockMvc.perform(post("/projections/{id}/seats/release", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(releaseBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(5));

        mockMvc.perform(post("/projections/{id}/seats/release", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(releaseBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(5));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"operationId":"%s","nombrePlaces":6}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEATS_UNAVAILABLE"));
    }

    private long createProjection(int seats) throws Exception {
        String movieJson = mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titre":"Film stock","dureeMinutes":90,"genre":"Comédie","ageMinimum":0}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long movieId = objectMapper.readTree(movieJson).get("id").asLong();

        String projectionBody = """
                {
                  "filmId": %d,
                  "nomSalle": "Salle stock",
                  "dateHeure": "%s",
                  "tarifUnitaire": 10.00,
                  "placesTotales": %d
                }
                """.formatted(movieId, LocalDateTime.now().plusDays(3).withNano(0), seats);
        String projectionJson = mockMvc.perform(post("/projections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(projectionBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(projectionJson).get("id").asLong();
    }
}
