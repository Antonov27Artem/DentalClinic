package ru.dentalclinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import ru.dentalclinic.entity.*;
import ru.dentalclinic.repository.*;
import java.time.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
@ContextConfiguration(initializers = PostgresTestDatabase.class)
@org.springframework.context.annotation.Import(DoctorTestFixture.class)
class ReleaseRegressionTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PatientRepository patients;
    @Autowired DoctorRepository doctors;
    @Autowired AppointmentRepository appointments;
    @Autowired ScheduleSlotRepository slots;
    @Autowired NotificationReadRepository reads;
    @Autowired ClinicalRecordRepository records;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void overviewUsesFirstFreeSlotPerDoctor() throws Exception {
        var first = doctors.findByUsername("doctor").orElseThrow();
        var second = new Doctor(); second.setVisitPrice(new java.math.BigDecimal("1000.00"));
        second.setFullName("Врач для проверки статистики");
        second.setSpecialization("Терапия");
        doctors.saveAndFlush(second);
        var now = LocalDateTime.now().withNano(0);
        for (int hours : new int[]{2, 6, 8, 10}) {
            var slot = new ScheduleSlot();
            slot.setDoctor(hours == 10 ? second : first);
            slot.setStartsAt(now.plusHours(hours));
            slot.setEndsAt(slot.getStartsAt().plusHours(1));
            slots.saveAndFlush(slot);
        }
        var booked = new Appointment();
        booked.setDoctor(first);
        booked.setPatient(patients.findAll().getFirst());
        booked.setAppointmentDateTime(now.plusHours(2));
        appointments.saveAndFlush(booked);
        mvc.perform(get("/").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(model().attribute("nextSlotWait", "8 ч"));
    }

    @Test void catalogMutationsAreAdminOnly() throws Exception {
        mvc.perform(get("/doctors/new").with(user("registrar").roles("REGISTRAR"))).andExpect(status().isForbidden());
        mvc.perform(post("/doctors/999999/delete").with(user("registrar").roles("REGISTRAR")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/doctors").with(user("registrar").roles("REGISTRAR")).with(csrf())).andExpect(status().isForbidden());
    }
    @Test void roleChangeInvalidatesActualLoginSession() throws Exception {
        var result=mvc.perform(formLogin().user("registrar").password("Registrar123!")).andExpect(status().is3xxRedirection()).andReturn();
        MockHttpSession session=(MockHttpSession)result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        try {
            jdbc.update("update authorities set authority=? where username=?", "ROLE_PATIENT", "registrar");
            mvc.perform(get("/reception").session(session)).andExpect(redirectedUrl("/login?expired"));
            assertThat(session.isInvalid()).isTrue();
        } finally { jdbc.update("update authorities set authority=? where username=?", "ROLE_REGISTRAR", "registrar"); }
    }
    @Test void rejectsOverlappingBookingsAndAllowsAdjacentHourAndReschedule() throws Exception {
        Patient p=new Patient(); p.setFullName("Регрессионный пациент"); p.setBirthDate(LocalDate.of(1995,1,1)); p=patients.save(p);
        Doctor d1=doctor("Регрессионный врач А"), d2=doctor("Регрессионный врач Б");
        LocalDateTime start=LocalDate.now().plusDays(40).atTime(10,0);
        ScheduleSlot a=slot(d1,start), b=slot(d2,start.plusMinutes(30)), c=slot(d2,start.plusHours(1)), next=slot(d1,start.plusHours(2));
        try {
            book(p,a); book(p,b);
            assertThat(appointments.findByPatientOrderByAppointmentDateTimeDesc(p)).hasSize(1);
            book(p,c);
            assertThat(appointments.findByPatientOrderByAppointmentDateTimeDesc(p)).hasSize(2);
            var first=appointments.findByPatientOrderByAppointmentDateTimeDesc(p).stream().filter(x->x.getDoctor().getId().equals(d1.getId())).findFirst().orElseThrow();
            mvc.perform(post("/reception/"+first.getId()+"/reschedule").with(user("registrar").roles("REGISTRAR")).with(csrf()).param("slotId",next.getId().toString())).andExpect(status().is3xxRedirection());
            assertThat(appointments.findById(first.getId()).orElseThrow().getAppointmentDateTime()).isEqualTo(next.getStartsAt());
            mvc.perform(post("/reception/"+first.getId()+"/cancel").with(user("registrar").roles("REGISTRAR")).with(csrf())).andExpect(status().is3xxRedirection());
            assertThat(appointments.findById(first.getId()).orElseThrow().getStatus()).isEqualTo("Отменён");
        } finally { appointments.deleteAll(appointments.findByPatientOrderByAppointmentDateTimeDesc(p)); slots.deleteAll(java.util.List.of(a,b,c,next)); doctors.deleteAll(java.util.List.of(d1,d2)); patients.delete(p); }
    }
    @Test void cancelledVisitDoesNotGrantMedicalCardAccess() throws Exception {
        Patient p=new Patient(); p.setFullName("Пациент отменённого визита"); p.setBirthDate(LocalDate.of(1990,1,1)); p=patients.save(p);
        Appointment a=new Appointment(); a.setDoctor(doctors.findByUsername("doctor").orElseThrow()); a.setPatient(p); a.setAppointmentDateTime(LocalDateTime.now().plusDays(1)); a.setStatus("Отменён"); a=appointments.save(a);
        try {mvc.perform(get("/medical-records/"+p.getId()).with(user("doctor").roles("DOCTOR"))).andExpect(status().isForbidden());}
        finally {appointments.delete(a);patients.delete(p);}
    }
    @Test void notificationsRequireAuthenticationAndKeepReadStatePerUser() throws Exception {
        Patient patient = new Patient();
        patient.setFullName("Пациент для уведомлений");
        patient.setBirthDate(LocalDate.of(1994, 1, 1));
        patient = patients.save(patient);
        Appointment visit = new Appointment();
        visit.setPatient(patient);
        visit.setDoctor(doctors.findByUsername("doctor").orElseThrow());
        visit.setAppointmentDateTime(LocalDateTime.now().plusDays(2));
        visit.setStatus("Запланирован");
        visit = appointments.save(visit);
        Long id = visit.getId();
        try {
            mvc.perform(get("/notifications/data")).andExpect(status().is3xxRedirection());
            mvc.perform(get("/notifications/data").with(user("doctor").roles("DOCTOR")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.id == " + id + ")].unread").value(org.hamcrest.Matchers.contains(true)));
            mvc.perform(get("/notifications/data").with(user("other-patient").roles("PATIENT")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
            mvc.perform(post("/notifications/" + id + "/read").with(user("doctor").roles("DOCTOR")))
                    .andExpect(status().isForbidden());
            for (int i = 0; i < 2; i++) {
                mvc.perform(post("/notifications/" + id + "/read").with(user("doctor").roles("DOCTOR")).with(csrf()))
                        .andExpect(status().isOk());
            }
            assertThat(reads.existsByUsernameAndAppointmentId("doctor", id)).isTrue();
            assertThat(reads.existsByUsernameAndAppointmentId("registrar", id)).isFalse();
            mvc.perform(get("/notifications/data").with(user("doctor").roles("DOCTOR")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.id == " + id + ")].unread").value(org.hamcrest.Matchers.contains(false)));
            mvc.perform(post("/notifications/read").with(user("registrar").roles("REGISTRAR")).with(csrf()))
                    .andExpect(status().isOk());
            assertThat(reads.existsByUsernameAndAppointmentId("registrar", id)).isTrue();
            mvc.perform(post("/notifications/clear").with(user("doctor").roles("DOCTOR")))
                    .andExpect(status().isForbidden());
            for (int i = 0; i < 2; i++) {
                mvc.perform(post("/notifications/clear").with(user("doctor").roles("DOCTOR")).with(csrf()))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.unreadCount").value(0));
            }
            mvc.perform(get("/notifications/data").with(user("doctor").roles("DOCTOR")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
            mvc.perform(get("/notifications/data").with(user("registrar").roles("REGISTRAR")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.id == " + id + ")].unread").value(org.hamcrest.Matchers.contains(false)));
            mvc.perform(get("/notifications/data").with(user("admin").roles("ADMIN")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.id == " + id + ")].unread").value(org.hamcrest.Matchers.contains(true)));
            assertThat(appointments.existsById(id)).isTrue();
            var newSlot = slot(visit.getDoctor(), LocalDateTime.now().plusDays(40));
            try {
                mvc.perform(post("/reception/" + id + "/reschedule").with(user("registrar").roles("REGISTRAR")).with(csrf())
                        .param("slotId", newSlot.getId().toString())).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("success"));
                mvc.perform(get("/notifications/data").with(user("doctor").roles("DOCTOR")))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.id == " + id + ")].unread").value(org.hamcrest.Matchers.contains(true)));
            } finally { slots.delete(newSlot); }
            mvc.perform(post("/notifications/999999999/read").with(user("doctor").roles("DOCTOR")).with(csrf()))
                    .andExpect(status().isNotFound());
        } finally {
            jdbc.update("delete from notification_reads where appointment_id=?", id);
            appointments.delete(visit);
            patients.delete(patient);
        }
    }

    @Test void clinicalEntryNeedsNoCatalogServiceAndRejectsManualLinks() throws Exception {
        Patient p = new Patient();
        p.setFullName("Пациент для проверки медицинской записи");
        p.setBirthDate(LocalDate.of(1995, 1, 1));
        p = patients.save(p);
        Appointment a = new Appointment();
        a.setPatient(p);
        a.setDoctor(doctors.findByUsername("doctor").orElseThrow());
        a.setAppointmentDateTime(LocalDate.now().atTime(10, 0));
        a.setStatus("Завершён");
        a = appointments.save(a);
        String url = "/medical-records/" + p.getId();
        try {
            mvc.perform(get(url).with(user("doctor").roles("DOCTOR")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("name=\"serviceId\""))))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"serviceDescription\"")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Связать с приёмом (необязательно)"))));
            mvc.perform(post(url + "/entries").with(user("doctor").roles("DOCTOR")).with(csrf())
                    .param("visitDate", LocalDate.now().toString()))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
            assertThat(records.findByPatientOrderByCreatedAtDesc(p)).isEmpty();
            mvc.perform(post(url + "/entries").with(user("doctor").roles("DOCTOR")).with(csrf())
                    .param("visitDate", LocalDate.now().toString()).param("diagnosis", "Тест")
                    .param("serviceDescription", "Описание процедуры"))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("success"));
            mvc.perform(post(url + "/entries").with(user("doctor").roles("DOCTOR")).with(csrf())
                    .param("serviceId", "-1").param("serviceName", "Подмена")
                    .param("appointmentId", a.getId().toString()).param("visitDate", LocalDate.now().toString())
                    .param("diagnosis", "Тест 2"))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("success"));
            var saved = records.findByPatientOrderByCreatedAtDesc(p);
            assertThat(saved).hasSize(2);
            for (var entry : saved) {
                assertThat(entry.getServiceName()).isNull();
                assertThat(entry.getAppointment()).isNull();
            }
            assertThat(saved).anyMatch(entry -> "Описание процедуры".equals(entry.getServiceDescription()));
        } finally {
            records.deleteAll(records.findByPatientOrderByCreatedAtDesc(p));
            appointments.delete(a);
            patients.delete(p);
        }
    }

    @Test void receptionBooksWithoutServiceAndDoesNotAcceptServiceInjection() throws Exception {
        Patient p=new Patient(); p.setFullName("Проверка записи без услуги"); p.setBirthDate(LocalDate.of(1990,1,1)); p=patients.save(p);
        Doctor d=doctors.findByUsername("doctor").orElseThrow();
        ScheduleSlot s=slot(d, LocalDate.now().plusDays(70).atTime(10,0));
        try {
            mvc.perform(get("/reception").with(user("registrar").roles("REGISTRAR")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString(d.getFullName() + " — " + d.getSpecialization())))
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("name=\"serviceId\""))));
            mvc.perform(post("/reception/book").with(user("registrar").roles("REGISTRAR")).with(csrf())
                    .param("patientId",p.getId().toString()).param("slotId",s.getId().toString())
                    .param("serviceId","-1"))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("success"));
            var saved=appointments.findByPatientOrderByAppointmentDateTimeDesc(p);
            assertThat(saved).hasSize(1);
            assertThat(saved.get(0).getService()).isNull();
            assertThat(saved.get(0).getVisitPrice()).isEqualByComparingTo(d.getVisitPrice());
            assertThat(saved.get(0).getStatus()).isEqualTo("Запланирован");
        } finally { appointments.deleteAll(appointments.findByPatientOrderByAppointmentDateTimeDesc(p)); slots.delete(s); patients.delete(p); }
    }

    @Test @org.springframework.transaction.annotation.Transactional
    void tariffSnapshotAndPolicyAccess() throws Exception {
        Patient p=new Patient(); p.setFullName("Проверка полиса");p.setBirthDate(LocalDate.of(1990,1,1));p.setUsername("policytest");p=patients.saveAndFlush(p);
        Doctor d=doctor("Врач с тарифом");d.setVisitPrice(new java.math.BigDecimal("1850.50"));doctors.saveAndFlush(d);
        ScheduleSlot s=slot(d,LocalDate.now().plusDays(90).atTime(10,0));
        mvc.perform(get("/portal/appointments/new").with(user("policytest").roles("PATIENT")))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("name=\"serviceId\""))));
        mvc.perform(post("/portal/appointments").with(user("policytest").roles("PATIENT")).with(csrf())
            .param("doctorId",d.getId().toString()).param("appointmentDateTime",s.getStartsAt().toString())
            .param("visitPrice","0.01").param("serviceId","-1")).andExpect(redirectedUrl("/portal"));
        var saved=appointments.findByPatientOrderByAppointmentDateTimeDesc(p);
        assertThat(saved).hasSize(1);assertThat(saved.getFirst().getVisitPrice()).isEqualByComparingTo("1850.50");assertThat(saved.getFirst().getService()).isNull();
        d.setVisitPrice(new java.math.BigDecimal("2500.00"));doctors.saveAndFlush(d);
        assertThat(appointments.findById(saved.getFirst().getId()).orElseThrow().getVisitPrice()).isEqualByComparingTo("1850.50");
        mvc.perform(post("/patients").with(user("registrar").roles("REGISTRAR")).with(csrf()).param("id",p.getId().toString())
            .param("fullName",p.getFullName()).param("birthDate",p.getBirthDate().toString()).param("policyNumber","0000123456789012")).andExpect(redirectedUrl("/patients"));
        assertThat(patients.findById(p.getId()).orElseThrow().getPolicyNumber()).isEqualTo("0000123456789012");
        mvc.perform(post("/patients").with(user("doctor").roles("DOCTOR")).with(csrf()).param("id",p.getId().toString()).param("policyNumber","forged")).andExpect(status().isForbidden());
        mvc.perform(post("/portal/profile").with(user("policytest").roles("PATIENT")).with(csrf()).param("fullName","Проверка полиса")
            .param("birthDate","1990-01-01").param("policyNumber","forged")).andExpect(redirectedUrl("/portal"));
        assertThat(patients.findById(p.getId()).orElseThrow().getPolicyNumber()).isEqualTo("0000123456789012");
        mvc.perform(get("/portal/profile").with(user("policytest").roles("PATIENT"))).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("0000123456789012")));
    }

    @Test @org.springframework.transaction.annotation.Transactional
    void policyFormRejectsInvalidNumbersAndRestrictsEditing() throws Exception {
        Patient p = new Patient();
        p.setFullName("Пациент для проверки формата ОМС");
        p.setBirthDate(LocalDate.of(1990, 1, 1));
        p.setPolicyNumber("11111111111111111111111111111111111111"); // legacy data
        p = patients.saveAndFlush(p);
        String id = p.getId().toString();
        String route = "/patients/" + id + "/policy";
        String record = "/medical-records/" + id;
        String html = mvc.perform(get(record).with(user("admin").roles("ADMIN")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(java.util.regex.Pattern.compile("<h2 class=\"h5\">Полис ОМС</h2>").matcher(html).results().count()).isEqualTo(1);
        mvc.perform(get(route).with(user("registrar").roles("REGISTRAR"))).andExpect(status().isOk())
            .andExpect(view().name("patients/policy"));
        for (String invalid : java.util.List.of("123456789012345", "12345678901234567", "123456789012345A", "1234 567890123456", "１２３４５６７８９０１２３４５６", "  ")) {
            mvc.perform(post(route).with(user("registrar").roles("REGISTRAR")).with(csrf()).param("policyNumber", invalid))
                .andExpect(status().isOk()).andExpect(view().name("patients/policy")).andExpect(model().attributeExists("policyError"));
            assertThat(patients.findById(p.getId()).orElseThrow().getPolicyNumber()).isEqualTo("11111111111111111111111111111111111111");
        }
        mvc.perform(post("/patients").with(user("admin").roles("ADMIN")).with(csrf())
            .param("id", id).param("fullName", p.getFullName()).param("birthDate", "1990-01-01").param("policyNumber", "abc"))
            .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("patient", "policyNumber"));
        for (String role : java.util.List.of("PATIENT", "DOCTOR")) {
            mvc.perform(get(route).with(user("test").roles(role))).andExpect(status().isForbidden());
            mvc.perform(post(route).with(user("test").roles(role)).with(csrf()).param("policyNumber", "1234567890123456"))
                .andExpect(status().isForbidden());
        }
        mvc.perform(post(route).with(user("registrar").roles("REGISTRAR")).with(csrf()).param("policyNumber", "0000123456789012"))
            .andExpect(redirectedUrl(record));
        assertThat(patients.findById(p.getId()).orElseThrow().getPolicyNumber()).isEqualTo("0000123456789012");
        mvc.perform(post(route).with(user("admin").roles("ADMIN")).with(csrf()).param("policyNumber", ""))
            .andExpect(redirectedUrl(record));
        assertThat(patients.findById(p.getId()).orElseThrow().getPolicyNumber()).isNull();
    }

    private Doctor doctor(String name){Doctor d=new Doctor(); d.setVisitPrice(new java.math.BigDecimal("1000.00"));d.setFullName(name);d.setSpecialization("Стоматолог-терапевт");return doctors.save(d);}
    private ScheduleSlot slot(Doctor doctor,LocalDateTime start){ScheduleSlot s=new ScheduleSlot();s.setDoctor(doctor);s.setStartsAt(start);s.setEndsAt(start.plusHours(1));return slots.save(s);}
    private void book(Patient p,ScheduleSlot s)throws Exception{mvc.perform(post("/reception/book").with(user("registrar").roles("REGISTRAR")).with(csrf()).param("patientId",p.getId().toString()).param("slotId",s.getId().toString())).andExpect(status().is3xxRedirection());}
}
