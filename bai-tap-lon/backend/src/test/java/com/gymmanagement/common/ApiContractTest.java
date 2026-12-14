package com.gymmanagement.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class ApiContractTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void successfulResponseWrapsTheDtoInData() {
        JsonNode json = mapper.valueToTree(ApiResponse.ok(Map.of("status", "UP")));
        assertThat(json.path("data").path("status").asText()).isEqualTo("UP");
        assertThat(json.size()).isEqualTo(1);
    }

    @Test
    void errorResponseKeepsThePublicCodeFieldMessagesAndRequestId() {
        JsonNode json = mapper.valueToTree(ApiErrorResponse.of(
                "VALIDATION_ERROR", "Dữ liệu không hợp lệ",
                Map.of("email", List.of("Email không hợp lệ")), "request-1"));
        JsonNode error = json.path("error");
        assertThat(error.path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(error.path("requestId").asText()).isEqualTo("request-1");
        assertThat(error.path("fields").path("email").get(0).asText()).isEqualTo("Email không hợp lệ");
    }

    @Test
    void invalidQueryParameterTypeReturnsBadRequest() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new ParameterController())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        mvc.perform(get("/test-api").param("page", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @RestController
    static class ParameterController {

        @GetMapping("/test-api")
        ApiResponse<Integer> list(@RequestParam int page) {
            return ApiResponse.ok(page);
        }
    }
}
