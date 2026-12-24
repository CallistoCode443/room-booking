package io.github.callistocode443.roombooking.common.exception;

import io.github.callistocode443.roombooking.ProblemAssertions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ApiExceptionHandlerTest.ProbeController.class)
@Import(ApiExceptionHandlerTest.ProbeController.class)
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void invalidBodyReportsBothFieldsWithoutReturningInput() throws Exception {
        mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":" ", "count":-12345}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:room-booking:problem:VALIDATION_ERROR"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/probe"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("name", "count")))
                .andExpect(jsonPath("$.errors[*].message", containsInAnyOrder(
                        "Укажите название.", "Укажите положительное число.")))
                .andExpect(content().string(not(containsString("-12345"))));
    }

    @Test
    void invalidQueryReportsPublicParameterName() throws Exception {
        mvc.perform(get("/probe").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].message").value("Размер должен быть положительным."));
    }

    @Test
    void malformedJsonDoesNotExposeParserDetails() throws Exception {
        mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content("{private-data"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(content().string(not(containsString("private-data"))));
    }

    @Test
    void validBodyReachesController() throws Exception {
        mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Тест", "count":1}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void unexpectedFailureHidesExceptionAndStackTrace() throws Exception {
        var failure = mvc.perform(get("/probe/failure").param("token", "private-data"));
        ProblemAssertions.assertProblem(failure, 500, "INTERNAL_ERROR", "/probe/failure");
        failure
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.instance").value("/probe/failure"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("private-data"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    @Test
    void unsupportedMethodPreservesAllowHeader() throws Exception {
        mvc.perform(post("/probe/failure"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @RestController
    static class ProbeController {
        @PostMapping("/probe")
        void create(@Valid @RequestBody Probe input) {
        }

        @GetMapping("/probe")
        void list(@RequestParam(name = "size") @Positive(message = "Размер должен быть положительным.") int limit) {
        }

        @GetMapping("/probe/failure")
        void failure() {
            throw new IllegalStateException("private-data");
        }
    }

    record Probe(@NotBlank(message = "Укажите название.") String name,
                 @Positive(message = "Укажите положительное число.") int count) {
    }
}
