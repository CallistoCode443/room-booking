package io.github.callistocode443.roombooking;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

public final class ProblemAssertions {
    private ProblemAssertions() {}

    public static void assertProblem(ResultActions result, int statusCode, String code, String path) throws Exception {
        result.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(statusCode))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.type").value("urn:room-booking:problem:" + code))
                .andExpect(jsonPath("$.instance").value(path))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());
        for (String internal : new String[]{"private-data", "org.springframework", "org.postgresql", "java.lang."}) {
            result.andExpect(content().string(not(containsString(internal))));
        }
    }
}
