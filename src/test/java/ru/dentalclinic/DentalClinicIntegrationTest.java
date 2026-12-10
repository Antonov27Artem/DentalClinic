package ru.dentalclinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import ru.dentalclinic.entity.Patient;
import ru.dentalclinic.entity.Doctor;
import ru.dentalclinic.entity.ServiceItem;
import ru.dentalclinic.entity.Appointment;
import ru.dentalclinic.repository.PatientRepository;
import ru.dentalclinic.repository.DoctorRepository;
import ru.dentalclinic.repository.ServiceItemRepository;
import ru.dentalclinic.repository.AppointmentRepository;
import ru.dentalclinic.repository.ScheduleSlotRepository;
import ru.dentalclinic.entity.ScheduleSlot;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = PostgresTestDatabase.class)
class DentalClinicIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PatientRepository patients;
    @Autowired DoctorRepository doctors;
    @Autowired ServiceItemRepository services;
    @Autowired AppointmentRepository appointments;
    @Autowired ScheduleSlotRepository scheduleSlots;

    @Test
    void initialAccountsDoNotIncludeDemoDoctor() {
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class)).isGreaterThanOrEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from authorities", Integer.class)).isGreaterThanOrEqualTo(2);
        assertThat(jdbc.queryForObject("select enabled from users where username='admin'", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from users where username='doctor'", Integer.class)).isZero();
        assertThat(doctors.findByUsername("doctor")).isEmpty();
    }

    @Test
    void receptionWorksBeforeAnyDoctorsAreCreated() throws Exception {
        mockMvc.perform(get("/reception").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("registrar").roles("REGISTRAR")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(
                    org.hamcrest.Matchers.containsString("Запись пациента")));
    }

    @Test
    void aboutShowsFullUniversityName() throws Exception {
        mockMvc.perform(get("/about").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(
                    org.hamcrest.Matchers.containsString("Финансовый университет при Правительстве Российской Федерации")));
    }

    @Test
    void adminCanAuthenticateAndOpenProtectedPages() throws Exception {
        mockMvc.perform(SecurityMockMvcRequestBuilders.formLogin()
                        .user("admin").password("Admin123!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(authenticated().withUsername("admin"));

        mockMvc.perform(get("/patients").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/doctors").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/services").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void incorrectPasswordIsRejected() throws Exception {
        mockMvc.perform(SecurityMockMvcRequestBuilders.formLogin()
                        .user("admin").password("wrong-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(unauthenticated());
    }

    @Test
    void patientCanRegisterAndIsRestrictedToPatientPortal() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/register")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("fullName", "Тестовый Пациент")
                        .param("birthDate", "1992-05-10")
                        .param("phone", "+79990000000")
                        .param("email", "patient-test@example.com")
                        .param("username", "Patient_Test")
                        .param("password", "Patient123!")
                        .param("confirmPassword", "Patient123!"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject("select authority from authorities where username='patient_test'", String.class)).isEqualTo("ROLE_PATIENT");
        assertThat(patients.findByUsername("patient_test")).isPresent();
        for (String login : java.util.List.of("Patient_Test", "patient_test", "PATIENT_TEST")) {
            var result = mockMvc.perform(SecurityMockMvcRequestBuilders.formLogin()
                            .user(login).password("Patient123!"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/portal"))
                    .andExpect(authenticated().withUsername("patient_test"))
                    .andReturn();
            var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
            assertThat(session).isNotNull();
            mockMvc.perform(get("/portal").session(session)).andExpect(status().isOk());
            mockMvc.perform(get("/patients").session(session)).andExpect(status().isForbidden());
        }
        mockMvc.perform(SecurityMockMvcRequestBuilders.formLogin()
                        .user("Patient_Test").password("wrong-password"))
                .andExpect(unauthenticated());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/register")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("fullName", "Повторный Пациент")
                        .param("birthDate", "1992-05-10")
                        .param("username", "PATIENT_TEST")
                        .param("password", "Patient123!")
                        .param("confirmPassword", "Patient123!"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.model().attribute("registrationError", "Этот логин уже занят. Выберите другой."));
    }


    @Test
    void adminCanSeeUnifiedUsersListAndOtherRolesCannot() throws Exception {
        mockMvc.perform(get("/users").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/users").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("doctor").roles("DOCTOR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void clinicInformationRequiresLogin() throws Exception {
        mockMvc.perform(get("/clinic")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/clinic").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN"))).andExpect(status().isOk());
    }

    @Test
    void patientAvailabilityShowsOnlySlotsPublishedByDoctor() throws Exception {
        Doctor doctor = new Doctor(); doctor.setVisitPrice(new java.math.BigDecimal("1000.00"));
        doctor.setFullName("Врач для расписания");
        doctor.setSpecialization("Терапевт");
        doctor = doctors.save(doctor);
        ScheduleSlot slot = new ScheduleSlot();
        slot.setDoctor(doctor);
        slot.setStartsAt(LocalDateTime.of(2030, 1, 15, 10, 30));
        slot.setEndsAt(LocalDateTime.of(2030, 1, 15, 11, 0));
        scheduleSlots.save(slot);
        mockMvc.perform(get("/portal/availability")
                .param("doctorId", doctor.getId().toString())
                .param("date", "2030-01-15")
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("patient_test").roles("PATIENT")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(org.hamcrest.Matchers.containsString("10:30")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(org.hamcrest.Matchers.containsString("11:00")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("09:00"))));
        scheduleSlots.delete(slot);
        doctors.delete(doctor);
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void calendarDoesNotIncludeMidnightOfNextDayOrMonth() throws Exception {
        Doctor doctor = new Doctor(); doctor.setVisitPrice(new java.math.BigDecimal("1000.00"));
        doctor.setFullName("Врач для проверки границ календаря");
        doctor.setSpecialization("Стоматолог-терапевт");
        doctor = doctors.saveAndFlush(doctor);
        LocalDate boundary = LocalDate.now().plusMonths(2).withDayOfMonth(1);
        ScheduleSlot slot = new ScheduleSlot();
        slot.setDoctor(doctor);
        slot.setStartsAt(boundary.atStartOfDay());
        slot.setEndsAt(boundary.atStartOfDay().plusHours(1));
        scheduleSlots.saveAndFlush(slot);
        var patient = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("calendar_test").roles("PATIENT");
        LocalDate previous = boundary.minusDays(1);
        mockMvc.perform(get("/portal/availability").param("doctorId", doctor.getId().toString())
                .param("date", previous.toString()).with(patient))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().json("[]"));
        mockMvc.perform(get("/portal/availability/month").param("doctorId", doctor.getId().toString())
                .param("year", String.valueOf(previous.getYear())).param("month", String.valueOf(previous.getMonthValue())).with(patient))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().json("[]"));
    }

    @Test
    void scheduleIsAvailableToStaff() throws Exception {
        mockMvc.perform(get("/schedule").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/schedule").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("doctor").roles("DOCTOR")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/schedule").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("registrar").roles("REGISTRAR")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/schedule").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("patient").roles("PATIENT"))).andExpect(status().isForbidden());
    }

    @Test
    void appointmentRepositorySupportsPatientHistoryDoctorSlotAndServiceLookups() {
        Patient patient = new Patient();
        patient.setFullName("Пациент для проверки репозитория");
        patient.setBirthDate(LocalDate.of(1991, 2, 3));
        patient = patients.save(patient);

        Doctor doctor = new Doctor(); doctor.setVisitPrice(new java.math.BigDecimal("1000.00"));
        doctor.setFullName("Врач для проверки репозитория");
        doctor.setSpecialization("Терапевт");
        doctor = doctors.save(doctor);

        ServiceItem service = new ServiceItem();
        service.setName("Услуга для проверки репозитория");
        service.setPrice(new BigDecimal("1000.00"));
        service = services.save(service);

        LocalDateTime slot = LocalDateTime.of(2030, 3, 10, 11, 0);
        Appointment appointment = new Appointment();
        appointment.setPatient(patient);
        appointment.setDoctor(doctor);
        appointment.setService(service);
        appointment.setAppointmentDateTime(slot);
        appointment.setStatus("Запланирован");
        appointment = appointments.save(appointment);

        assertThat(appointments.findByPatientOrderByAppointmentDateTimeDesc(patient))
                .extracting(Appointment::getId).contains(appointment.getId());
        assertThat(appointments.existsByDoctor_IdAndAppointmentDateTimeAndStatusNot(
                doctor.getId(), slot, "Отменён")).isTrue();
        assertThat(appointments.existsByService_Id(service.getId())).isTrue();

        appointments.delete(appointment);
        services.delete(service);
        doctors.delete(doctor);
        patients.delete(patient);
    }

    @Test
    void patientDoctorServiceAndAppointmentCanBePersisted() {
        Patient patient = new Patient();
        patient.setFullName("Тестовый Пациент");
        patient.setBirthDate(LocalDate.of(1990, 1, 1));
        patient = patients.save(patient);

        Doctor doctor = new Doctor(); doctor.setVisitPrice(new java.math.BigDecimal("1000.00"));
        doctor.setFullName("Тестовый Врач");
        doctor.setSpecialization("Терапевт");
        doctor = doctors.save(doctor);

        ServiceItem service = new ServiceItem();
        service.setName("Тестовая консультация");
        service.setDescription("Проверка сохранения записи");
        service.setPrice(new BigDecimal("1500.00"));
        service = services.save(service);

        Appointment appointment = new Appointment();
        appointment.setPatient(patient);
        appointment.setDoctor(doctor);
        appointment.setService(service);
        appointment.setAppointmentDateTime(LocalDateTime.of(2030, 1, 15, 10, 0));
        appointment.setStatus("Запланирован");
        appointment = appointments.save(appointment);

        assertThat(patients.findById(patient.getId())).isPresent();
        assertThat(doctors.findById(doctor.getId())).isPresent();
        assertThat(services.findById(service.getId())).isPresent();
        assertThat(appointments.findById(appointment.getId())).isPresent();

        appointments.deleteById(appointment.getId());
        patients.deleteById(patient.getId());
        doctors.deleteById(doctor.getId());
        services.deleteById(service.getId());
    }
}
