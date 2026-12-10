package ru.dentalclinic;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

/** Изолирует тесты от рабочих данных: отдельная БД, роль и схема каждого контекста. */
public class PostgresTestDatabase implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    private static final String DATABASE = "dental_clinic_test";
    private static final String USER = "dental_test";

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        var environment = context.getEnvironment();
        String host = environment.getProperty("TEST_DB_HOST", "localhost");
        String port = environment.getProperty("TEST_DB_PORT", "5432");
        String password = environment.getProperty("TEST_DB_PASSWORD", "DentalTest123!");
        if (!host.matches("[A-Za-z0-9.\\-]+") || !port.matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("Некорректный адрес тестовой БД.");
        }
        String url = "jdbc:postgresql://" + host + ":" + port + "/" + DATABASE;
        String schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(url, USER, password);
             var statement = connection.createStatement()) {
            try (var result = statement.executeQuery("SELECT current_database(), current_user")) {
                if (!result.next() || !DATABASE.equals(result.getString(1)) || !USER.equals(result.getString(2))) {
                    throw new IllegalStateException("Тесты допускаются только в отдельной БД dental_clinic_test.");
                }
            }
            statement.execute("CREATE SCHEMA " + schema + " AUTHORIZATION " + USER);
        } catch (SQLException ex) {
            throw new IllegalStateException("Не удалось подготовить тестовую БД. Выполните setup-postgresql.ps1.", ex);
        }
        TestPropertyValues.of(
                "spring.datasource.url=" + url + "?currentSchema=" + schema,
                "spring.datasource.username=" + USER,
                "spring.datasource.password=" + password,
                "spring.datasource.driver-class-name=org.postgresql.Driver",
                "spring.jpa.hibernate.ddl-auto=create",
                "spring.jpa.properties.hibernate.default_schema=" + schema,
                "spring.sql.init.mode=always",
                "app.demo.enabled=true"
        ).applyTo(context);
        context.addApplicationListener(event -> {
            if (!(event instanceof ContextClosedEvent)) return;
            try (var connection = DriverManager.getConnection(url, USER, password);
                 var statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            } catch (SQLException ex) {
                System.err.println("Не удалось удалить тестовую схему " + schema + ": " + ex.getSQLState());
            }
        });
    }
}
