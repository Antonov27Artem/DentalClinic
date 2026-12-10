package ru.dentalclinic.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@Controller
public class HealthController {
    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health/database")
    @ResponseBody
    public Map<String, Object> databaseHealth() {
        Integer result = jdbcTemplate.queryForObject("select 1", Integer.class);
        return Map.of("application", "UP", "database", result != null && result == 1 ? "UP" : "DOWN");
    }
}
