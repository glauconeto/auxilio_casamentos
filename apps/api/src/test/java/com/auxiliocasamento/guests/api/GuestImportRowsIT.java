package com.auxiliocasamento.guests.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Linhas da importação CSV que antes derrubavam o arquivo inteiro com 500 (spec guests.md §5,
 * regra 6): limite de coluna estourado, caractere nulo e grupo de nome repetido.
 */
@SpringBootTest
@AutoConfigureMockMvc
class GuestImportRowsIT {

    private static final String HEADER = "name,email,phone,group,companions_allowed,dietary_restrictions\n";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String newMemberToken() throws Exception {
        String email = "import-" + UUID.randomUUID() + "@example.com";
        return json(mvc.perform(post("/api/v1/auth/register")
                                .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + email
                                        + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                        .andReturn())
                .get("accessToken")
                .asText();
    }

    private UUID newEvent(String token) throws Exception {
        return UUID.fromString(json(mvc.perform(post("/api/v1/events")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Casamento\"}"))
                        .andReturn())
                .get("id")
                .asText());
    }

    private UUID newGroup(String token, UUID eventId, String name) throws Exception {
        return UUID.fromString(json(mvc.perform(post("/api/v1/events/" + eventId + "/guest-groups")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"" + name + "\"}"))
                        .andReturn())
                .get("id")
                .asText());
    }

    private MvcResult importCsv(String token, UUID eventId, String csv) throws Exception {
        MockMultipartFile file =
                new MockMultipartFile("file", "guests.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        return mvc.perform(multipart("/api/v1/events/" + eventId + "/guests/import")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andReturn();
    }

    private List<String> errors(JsonNode body) {
        List<String> errors = new ArrayList<>();
        body.get("errors").forEach(error -> errors.add(error.asText()));
        return errors;
    }

    private UUID groupOf(UUID eventId, String guestName) {
        return jdbc.queryForObject(
                "SELECT group_id FROM guests WHERE event_id = ? AND name = ?", UUID.class, eventId, guestName);
    }

    @Test
    @Tag("input-error-responses.AC-06")
    @Tag("input-error-responses.AV-07")
    @DisplayName("linha acima do limite da coluna ou com caractere nulo é pulada; as demais são importadas")
    void rowsOverTheColumnLimitsAreSkipped() throws Exception {
        String token = newMemberToken();
        UUID eventId = newEvent(token);
        String csv = HEADER
                + "Ana,ana@example.com,11999999999,,1,sem cebola\n"
                + "N".repeat(256) + ",,,,0,\n"
                + "Bia," + "b".repeat(250) + "@example.com,,,0,\n"
                + "Carla,," + "9".repeat(31) + ",,0,\n"
                + "Duda,,,,0," + "r".repeat(501) + "\n"
                + "Eva\u0000,,,,0,\n";

        MvcResult result = importCsv(token, eventId, csv);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("imported").asInt()).isEqualTo(1);
        assertThat(body.get("skipped").asInt()).isEqualTo(5);
        assertThat(errors(body))
                .hasSize(5)
                .anySatisfy(error -> assertThat(error).startsWith("linha 3:").contains("nome"))
                .anySatisfy(error -> assertThat(error).startsWith("linha 4:").contains("e-mail"))
                .anySatisfy(error -> assertThat(error).startsWith("linha 5:").contains("telefone"))
                .anySatisfy(error -> assertThat(error).startsWith("linha 6:").contains("restrições"))
                .anySatisfy(error -> assertThat(error).startsWith("linha 7:").contains("caractere nulo"));
        assertThat(jdbc.queryForList("SELECT name FROM guests WHERE event_id = ?", String.class, eventId))
                .containsExactly("Ana");
    }

    @Test
    @Tag("input-error-responses.AC-07")
    @Tag("input-error-responses.AV-08")
    @DisplayName("com grupos que só diferem em maiúsculas vale a grafia idêntica; sem ela, grupo ambíguo")
    void groupsDifferingOnlyInCase() throws Exception {
        String token = newMemberToken();
        UUID eventId = newEvent(token);
        UUID capitalized = newGroup(token, eventId, "Familia");
        UUID lowercase = newGroup(token, eventId, "familia");
        String csv = HEADER + "Ana,,,Familia,0,\n" + "Bia,,,familia,0,\n" + "Carla,,,FAMILIA,0,\n";

        MvcResult result = importCsv(token, eventId, csv);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("imported").asInt()).isEqualTo(2);
        assertThat(errors(body))
                .singleElement()
                .asString()
                .startsWith("linha 4:")
                .contains("grupo ambíguo");
        assertThat(groupOf(eventId, "Ana")).isEqualTo(capitalized);
        assertThat(groupOf(eventId, "Bia")).isEqualTo(lowercase);
    }

    @Test
    @Tag("input-error-responses.AC-07")
    @Tag("input-error-responses.AV-09")
    @DisplayName("um único grupo casa sem diferenciar maiúsculas; dois de nome idêntico são ambíguos")
    void singleCaseInsensitiveMatchAndIdenticalNames() throws Exception {
        String token = newMemberToken();
        UUID eventId = newEvent(token);
        UUID friends = newGroup(token, eventId, "Amigos");
        newGroup(token, eventId, "Padrinhos");
        newGroup(token, eventId, "Padrinhos");
        String csv = HEADER + "Ana,,,amigos,0,\n" + "Bia,,,Padrinhos,0,\n";

        MvcResult result = importCsv(token, eventId, csv);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("imported").asInt()).isEqualTo(1);
        assertThat(errors(body))
                .singleElement()
                .asString()
                .startsWith("linha 3:")
                .contains("grupo ambíguo");
        assertThat(groupOf(eventId, "Ana")).isEqualTo(friends);
    }
}
