package ru.dentalclinic;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import ru.dentalclinic.entity.Doctor;
import ru.dentalclinic.repository.DoctorRepository;

/** Только тестовая схема; в рабочую БД врач не добавляется. */
@TestConfiguration(proxyBeanMethods = false)
class DoctorTestFixture {
    @Bean
    CommandLineRunner testDoctor(JdbcUserDetailsManager users, PasswordEncoder encoder, DoctorRepository doctors) {
        return args -> {
            if (!users.userExists("doctor")) users.createUser(User.withUsername("doctor")
                    .password(encoder.encode("TestDoctor123!")).roles("DOCTOR").build());
            if (doctors.findByUsername("doctor").isEmpty()) {
                Doctor d = new Doctor(); d.setVisitPrice(new java.math.BigDecimal("1000.00"));
                d.setFullName("Врач интеграционных тестов");
                d.setSpecialization("Стоматолог-терапевт");
                d.setUsername("doctor");
                doctors.save(d);
            }
        };
    }
}
