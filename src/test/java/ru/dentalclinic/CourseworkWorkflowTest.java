package ru.dentalclinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import ru.dentalclinic.entity.*;
import ru.dentalclinic.repository.*;
import java.time.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
@ContextConfiguration(initializers = PostgresTestDatabase.class)
@org.springframework.context.annotation.Import(DoctorTestFixture.class)
class CourseworkWorkflowTest {
    @Autowired MockMvc mvc;
    @Autowired PatientRepository patients;
    @Autowired DoctorRepository doctors;
    @Autowired ScheduleSlotRepository slots;
    @Autowired AppointmentRepository appointments;
    @Test void receptionRestrictedAndCsrfRequired() throws Exception {
        mvc.perform(get("/reception")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/reception").with(user("doctor").roles("DOCTOR"))).andExpect(status().isForbidden());
        mvc.perform(get("/reception").with(user("registrar").roles("REGISTRAR"))).andExpect(status().isOk());
        mvc.perform(post("/reception/book").with(user("registrar").roles("REGISTRAR"))).andExpect(status().isForbidden());
    }
    @Test void registrarBooksOnlyOnceAndDoctorSeesArrival() throws Exception {
        Patient p = new Patient(); p.setFullName("Учебный пациент workflow"); p.setBirthDate(LocalDate.of(1999,1,1)); p=patients.save(p);
        Doctor d = doctors.findByUsername("doctor").orElseThrow();
        ScheduleSlot slot = new ScheduleSlot(); slot.setDoctor(d); slot.setStartsAt(LocalDate.now().plusDays(20).atTime(12,0)); slot.setEndsAt(slot.getStartsAt().plusHours(1)); slot=slots.save(slot);
        try {
            for(int i=0;i<2;i++) mvc.perform(post("/reception/book").with(user("registrar").roles("REGISTRAR")).with(csrf()).param("patientId",p.getId().toString()).param("slotId",slot.getId().toString())).andExpect(status().is3xxRedirection());
            var list=appointments.findByPatientOrderByAppointmentDateTimeDesc(p);
            assertThat(list).hasSize(1);
            Appointment a=list.getFirst(); // Arrival must work even before the scheduled day.
            mvc.perform(post("/doctor/appointments/"+a.getId()+"/start").with(user("doctor").roles("DOCTOR")).with(csrf())).andExpect(status().is3xxRedirection());
            assertThat(appointments.findById(a.getId()).orElseThrow().getStartedAt()).isNull();
            mvc.perform(post("/reception/"+a.getId()+"/arrive").with(user("registrar").roles("REGISTRAR")).with(csrf())).andExpect(status().is3xxRedirection());
            mvc.perform(get("/doctor/appointments").param("rowsOnly","true").with(user("doctor").roles("DOCTOR")))
                    .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("✓ Пациент прибыл")));
            mvc.perform(post("/doctor/appointments/"+a.getId()+"/start").with(user("foreign-doctor").roles("DOCTOR")).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(post("/doctor/appointments/"+a.getId()+"/start").with(user("doctor").roles("DOCTOR")).with(csrf())).andExpect(status().is3xxRedirection());
            var actual=appointments.findById(a.getId()).orElseThrow();
            assertThat(actual.getStartedAt()).isAfterOrEqualTo(actual.getArrivedAt());
            assertThat(actual.getStatus()).isEqualTo("На приёме");
            mvc.perform(post("/doctor/appointments/"+a.getId()+"/finish").with(user("doctor").roles("DOCTOR")).with(csrf())).andExpect(status().is3xxRedirection());
            assertThat(appointments.findById(a.getId()).orElseThrow().getStatus()).isEqualTo("Завершён");
            mvc.perform(get("/").with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("averageWait","waitCount"));
        } finally { appointments.deleteAll(appointments.findByPatientOrderByAppointmentDateTimeDesc(p)); slots.delete(slot); patients.delete(p); }
    }
    @Test void registrarCanMarkLateArrivalOnlyOnce() throws Exception {
        Patient p = new Patient(); p.setFullName("Пациент опоздавшего визита"); p.setBirthDate(LocalDate.of(1999,1,1)); p=patients.save(p);
        Appointment a = new Appointment(); a.setPatient(p); a.setDoctor(doctors.findByUsername("doctor").orElseThrow()); a.setAppointmentDateTime(LocalDateTime.now().minusDays(2)); a=appointments.save(a);
        try {
            String url = "/reception/" + a.getId() + "/arrive";
            mvc.perform(post(url).with(user("doctor").roles("DOCTOR")).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(post(url).with(user("registrar").roles("REGISTRAR")).with(csrf())).andExpect(status().is3xxRedirection());
            var actual = appointments.findById(a.getId()).orElseThrow();
            assertThat(actual.getStatus()).isEqualTo("Ожидает");
            assertThat(actual.getArrivedAt()).isNotNull();
            mvc.perform(post(url).with(user("registrar").roles("REGISTRAR")).with(csrf())).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
            assertThat(appointments.findById(a.getId()).orElseThrow().getArrivedAt()).isEqualTo(actual.getArrivedAt());
        } finally { appointments.delete(a); patients.delete(p); }
    }
    @Test void patientNameRenderedAsTextNotScript() throws Exception {
        Patient p=new Patient(); p.setFullName("<script>alert(1)</script>"); p.setBirthDate(LocalDate.of(1990,1,1)); p=patients.save(p);
        try { mvc.perform(get("/patients").param("q","<script>").with(user("registrar").roles("REGISTRAR"))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;script&gt;"))).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("<script>alert(1)</script>")))); }
        finally { patients.delete(p); }
    }
}
