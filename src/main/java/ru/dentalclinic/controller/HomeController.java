package ru.dentalclinic.controller;

import org.springframework.stereotype.Controller;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import ru.dentalclinic.repository.PatientRepository;
import ru.dentalclinic.repository.DoctorRepository;
import ru.dentalclinic.repository.AppointmentRepository;
import ru.dentalclinic.repository.ServiceItemRepository;

@Controller
public class HomeController {
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final ServiceItemRepository services;
    private final AppointmentRepository appointments;

    public HomeController(PatientRepository patients, DoctorRepository doctors,
                          ServiceItemRepository services, AppointmentRepository appointments) {
        this.patients = patients;
        this.doctors = doctors;
        this.services = services;
        this.appointments = appointments;
    }

    @GetMapping("/")
    public String index(Authentication authentication, Model model) {
        if (authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_PATIENT"))) {
            return "redirect:/portal";
        }
        if (authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()))) {
            model.addAttribute("userCount", jdbc.queryForObject("select count(*) from users", Long.class));
            Long hours = jdbc.queryForObject("""
                    with clock as (select cast(? as timestamp) as now),
                    first_free as (
                        select min(s.starts_at) as starts_at
                        from schedule_slots s join doctors d on d.id=s.doctor_id cross join clock
                        where d.visit_price is not null and s.starts_at > clock.now
                          and not exists (
                              select 1 from appointments a
                              where a.doctor_id = s.doctor_id and a.status <> 'Отменён'
                                and a.appointment_date_time < s.ends_at
                                and a.appointment_date_time + interval '1 hour' > s.starts_at)
                        group by s.doctor_id)
                    select round(avg(extract(epoch from (first_free.starts_at - clock.now))) / 3600)::bigint
                    from first_free cross join clock
                    """, Long.class, java.time.LocalDateTime.now());
            model.addAttribute("nextSlotWait", hours == null ? "Нет интервалов" : hours + " ч");
        }
        model.addAttribute("patientCount", patients.count());
        model.addAttribute("doctorCount", doctors.count());
        model.addAttribute("serviceCount", doctors.findAll().stream().filter(d -> d.getVisitPrice()!=null).count());
        model.addAttribute("appointmentCount", appointments.count());
        return "index";
    }

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @GetMapping("/about")
    public String about(Model model) {
        model.addAttribute("authorContact", authorContact); model.addAttribute("authorPeriod", authorPeriod); return "about";
    }
    @org.springframework.beans.factory.annotation.Value("${app.author.contact:+79169068808}") private String authorContact;
    @org.springframework.beans.factory.annotation.Value("${app.author.period:01.10.2026 - 01.12.2026}") private String authorPeriod;

    @GetMapping("/login")
    public String login() { return "login"; }
}
