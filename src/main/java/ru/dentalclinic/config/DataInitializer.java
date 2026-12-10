package ru.dentalclinic.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.dentalclinic.entity.*;
import ru.dentalclinic.repository.*;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Не перезаписывает существующие роли, пароли и профили при перезапуске. */
@Configuration
public class DataInitializer {
    @Bean
    CommandLineRunner initializeDemoAccounts(JdbcUserDetailsManager users, PasswordEncoder encoder,
            JdbcTemplate jdbc, PatientRepository patients,
            ServiceItemRepository services, @Value("${app.demo.enabled:true}") boolean demoEnabled) {
        return args -> {
            // Справочник видов медицинских записей, не тарифы и не профили врачей.
            if (services.count()==0) {
                for (String name : new String[]{"Консультация стоматолога","Диагностика","Лечение","Профессиональная гигиена","Хирургическое вмешательство","Протезирование","Ортодонтическое лечение"}) {
                    ServiceItem item=new ServiceItem(); item.setName(name); item.setPrice(BigDecimal.ZERO); services.save(item);
                }
            }
            if (!demoEnabled || jdbc.queryForObject("select count(*) from clinic_initialization where name='demo-v1'",Long.class)>0) return;
            createIfMissing(users, encoder, jdbc, "admin", "Admin123!", "ADMIN", "Главный администратор");
            createIfMissing(users, encoder, jdbc, "registrar", "Registrar123!", "REGISTRAR", "Сотрудник регистратуры");
            if (patients.count()==0) {
                Patient p=new Patient(); p.setFullName("Демонстрационный пациент"); p.setBirthDate(LocalDate.of(1995,5,20)); p.setEmail("demo@example.invalid"); patients.save(p);
            }
            jdbc.update("insert into clinic_initialization(name) values (?)", "demo-v1");
        };
    }
    private void createIfMissing(JdbcUserDetailsManager users, PasswordEncoder encoder, JdbcTemplate jdbc,
            String username, String password, String role, String displayName) {
        if (users.userExists(username)) return;
        users.createUser(User.withUsername(username).password(encoder.encode(password)).roles(role).disabled(false).build());
        jdbc.update("UPDATE users SET display_name=? WHERE username=?",displayName,username);
    }
}
