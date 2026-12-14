package com.gymmanagement.health;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.ApiResponse;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping("/api/v1/health")
    public ApiResponse<HealthStatus> getHealth() {
        try (var connection = dataSource.getConnection()) {
            if (connection.isValid(2)) {
                return ApiResponse.ok(new HealthStatus("UP"));
            }
        } catch (SQLException ignored) {
            // Return the same public response for connection or validation failure.
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "SERVICE_UNAVAILABLE", "Hệ thống chưa sẵn sàng.");
    }

    public record HealthStatus(String status) {}
}
