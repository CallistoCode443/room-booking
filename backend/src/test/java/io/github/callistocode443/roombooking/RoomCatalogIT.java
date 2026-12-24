package io.github.callistocode443.roombooking;

import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class RoomCatalogIT {
    private static final String ROOMS = "/api/v1/rooms";
    private static final String ITEMS = "/api/v1/equipment";
    private static final String AUTH = "/api/v1/auth/";
    private static final String ROOM = """
            {"name":"Нева","floor":2,"location":"А","capacity":8,"equipmentIds":[%s],"version":0}
            """;
    @TempDir static Path images;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("rooms.image-directory", images::toString);
    }

    private AbstractMockHttpServletRequestBuilder<?> csrf(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        var response = mvc.perform(get(AUTH + "csrf")).andReturn().getResponse();
        var body = json.readTree(response.getContentAsByteArray());
        return request.cookie(response.getCookie("XSRF-TOKEN"))
                .header(body.get("headerName").asString(), body.get("token").asString());
    }

    private Cookie login(String name) throws Exception {
        return mvc.perform(csrf(post(AUTH + "login")).contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s@example.test","password":"example-admin-only"}
                """.formatted(name))).andExpect(status().isOk()).andReturn().getResponse().getCookie("access_token");
    }

    private JsonNode write(Cookie user, AbstractMockHttpServletRequestBuilder<?> request, String data, int expected)
            throws Exception {
        var result = mvc.perform(csrf(request).cookie(user).contentType(MediaType.APPLICATION_JSON).content(data))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return expected == 204 ? null : json.readTree(result.getContentAsByteArray());
    }

    @Test
    void equipmentNamesStartWithCapitalAndIgnoreCaseForDuplicates() throws Exception {
        var admin = login("admin");
        var phone = write(admin, post(ITEMS), "{\"name\":\" телефон \"}", 201);
        assertThat(phone.get("name").asString()).isEqualTo("Телефон");
        for (String name : java.util.List.of("Телефон", "телефон", "ТЕЛЕФОН")) {
            var error = write(admin, post(ITEMS), "{\"name\":\"" + name + "\"}", 409);
            assertThat(error.get("code").asString()).isEqualTo("EQUIPMENT_ALREADY_EXISTS");
        }
        var other = write(admin, post(ITEMS), "{\"name\":\"HDMI\"}", 201);
        String path = ITEMS + "/" + other.get("id").asLong();
        write(admin, put(path), "{\"name\":\"телефон\"}", 409);
        var renamed = write(admin, put(path), "{\"name\":\"кабель HDMI\"}", 200);
        assertThat(renamed.get("name").asString()).isEqualTo("Кабель HDMI");
        write(admin, put(path), "{\"name\":\"Кабель HDMI\"}", 200);
    }

    @Test
    void assignedEquipmentSurvivesReloadAndCannotBeDeletedUntilDetached() throws Exception {
        var admin = login("admin");
        String name = "{\"name\":\"Экран\"}";
        long item = write(admin, post(ITEMS), name, 201).get("id").asLong();
        write(admin, post(ITEMS), name, 409);
        String data = ROOM.formatted(item);
        write(admin, post(ROOMS), data.replace(":8", ":0"), 400);
        var room = write(admin, post(ROOMS), data, 201);
        long id = room.get("id").asLong();
        String path = ROOMS + "/" + id;
        assertThat(write(admin, post(ROOMS), data, 409).get("code").asString()).isEqualTo("ROOM_ALREADY_EXISTS");
        String link = "INSERT INTO room_equipment (room_id, equipment_id) VALUES (?, ?)";
        assertThatThrownBy(() -> jdbc.update(link, id, item)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(link, id, -1)).isInstanceOf(DataIntegrityViolationException.class);
        mvc.perform(get(path).cookie(admin)).andExpect(jsonPath("$.equipment[0].name").value("Экран"));
        write(admin, delete(ITEMS + "/" + item), "", 409);
        write(admin, put(path), ROOM.formatted(""), 200);
        assertThat(write(admin, put(path), data, 409).get("code").asString()).isEqualTo("OPTIMISTIC_LOCK_CONFLICT");
        write(admin, delete(ITEMS + "/" + item), "", 204);
    }

    @Test
    void employeeCannotWriteOrSeeDisabledRoomsAndImages() throws Exception {
        mvc.perform(csrf(post(AUTH + "register")).contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"staff@example.test","password":"example-admin-only","firstName":"Иван","lastName":"Иванов"}
                """)).andExpect(status().isCreated());
        var employee = login("staff");
        var admin = login("admin");
        String data = ROOM.formatted("").replace("Нева", "Волга");
        long id = write(admin, post(ROOMS), data, 201).get("id").asLong();
        String path = ROOMS + "/" + id;
        mvc.perform(get(ROOMS)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).cookie(employee)).andExpect(status().isOk());
        for (var request : java.util.List.of(post(ROOMS), put(path), patch(path + "/status"),
                put(path + "/image"), delete(path + "/image"), post(ITEMS), put(ITEMS + "/1"), delete(ITEMS + "/1"))) {
            write(employee, request, data, 403);
        }
        write(admin, patch(path + "/status"), "{\"active\":false,\"version\":0}", 200);
        mvc.perform(get(ROOMS + "?includeInactive=true").cookie(employee))
                .andExpect(jsonPath("$[?(@.name == 'Волга')]").isEmpty());
        mvc.perform(get(path).cookie(employee)).andExpect(status().isNotFound());
        mvc.perform(get(path + "/image").cookie(employee)).andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
        write(admin, patch(path + "/status"), "{\"active\":true,\"version\":1}", 200);
        mvc.perform(get(path).cookie(employee)).andExpect(status().isOk());
    }

    @Test
    void invalidPhotoKeepsPreviousFileAndReplacementCleansUp() throws Exception {
        var admin = login("admin");
        var room = write(admin, post(ROOMS), ROOM.formatted("").replace("Нева", "Дон"), 201);
        String path = ROOMS + "/" + room.get("id").asLong() + "/image";
        int version = 0;
        for (String format : java.util.List.of("png", "jpg")) {
            var bytes = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), format, bytes);
            mvc.perform(csrf(multipart(HttpMethod.PUT, path).file("file", bytes.toByteArray())
                    .param("version", String.valueOf(version++))).cookie(admin)).andExpect(status().isOk());
            assertThat(images).isDirectoryContaining("glob:**." + format);
            assertThat(images.toFile().list()).hasSize(1);
            for (byte[] invalid : new byte[][] {new byte[10], new byte[5242881]}) {
                mvc.perform(csrf(multipart(HttpMethod.PUT, path).file("file", invalid)
                        .param("version", String.valueOf(version))).cookie(admin)).andExpect(status().isBadRequest());
            }
            mvc.perform(get(path).cookie(admin)).andExpect(content().bytes(bytes.toByteArray()));
        }
        write(admin, delete(path + "?version=2"), "", 200);
        assertThat(images).isEmptyDirectory();
    }
}
