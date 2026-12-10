package ru.dentalclinic.service;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import ru.dentalclinic.controller.RegistrationForm;
import ru.dentalclinic.entity.Patient;
import ru.dentalclinic.repository.PatientRepository;
@Service
public class PatientRegistrationService {
    private final JdbcUserDetailsManager users;
    private final PasswordEncoder encoder;
    private final PatientRepository patients;
    private final JdbcTemplate jdbc;
    public PatientRegistrationService(JdbcUserDetailsManager users, PasswordEncoder encoder, PatientRepository patients, JdbcTemplate jdbc) {
        this.users=users; this.encoder=encoder; this.patients=patients; this.jdbc=jdbc;
    }
    @Transactional
    public void register(RegistrationForm form) {
        String username=form.getUsername().trim().toLowerCase(java.util.Locale.ROOT);
        if(jdbc.queryForObject("select count(*) from users where lower(username)=lower(?)",Long.class,username)>0 || patients.existsByUsername(username) || jdbc.queryForObject("select count(*) from retired_usernames where lower(username)=lower(?)",Long.class,username)>0)
            throw new IllegalArgumentException("Этот логин уже занят. Выберите другой.");
        if(!form.getPassword().equals(form.getConfirmPassword()))
            throw new IllegalArgumentException("Пароли не совпадают.");
        if(form.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) throw new IllegalArgumentException("Пароль не должен превышать 72 байта UTF-8.");
        var account=User.withUsername(username).password(encoder.encode(form.getPassword())).roles("PATIENT").disabled(false).build();
        users.createUser(account);
        jdbc.update("UPDATE users SET display_name = ? WHERE username = ?", form.getFullName().trim(), username);
        Patient patient=new Patient();
        patient.setFullName(form.getFullName().trim());
        patient.setBirthDate(form.getBirthDate());
        patient.setPhone(form.getPhone());
        patient.setEmail(form.getEmail());
        patient.setUsername(username);
        patients.save(patient);
    }
}
