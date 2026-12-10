package ru.dentalclinic.controller;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import ru.dentalclinic.repository.AppointmentRepository;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/doctor/appointments")
public class DoctorAppointmentsController {
    private final AppointmentRepository appointments;
    private final ru.dentalclinic.repository.DoctorRepository doctors;
    public DoctorAppointmentsController(AppointmentRepository appointments, ru.dentalclinic.repository.DoctorRepository doctors) { this.appointments = appointments; this.doctors=doctors; }
    @GetMapping public String index(Authentication auth, Model model, @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean rowsOnly) {
        if (auth == null || auth.getAuthorities().stream().noneMatch(a -> "ROLE_DOCTOR".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority())))
            throw new AccessDeniedException("Раздел доступен только врачу или администратору.");
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        var rows = admin
                ? appointments.findByStatusNotOrderByAppointmentDateTimeAsc("Отменён")
                : appointments.findByDoctor_UsernameAndStatusNotOrderByAppointmentDateTimeAsc(auth.getName(), "Отменён");
        model.addAttribute("appointments", rows.stream().filter(a -> ("Запланирован".equals(a.getStatus()) && a.getAppointmentDateTime().isAfter(LocalDateTime.now())) || "Ожидает".equals(a.getStatus()) || "На приёме".equals(a.getStatus())).toList());
        return rowsOnly ? "doctor/appointments :: visitRows" : "doctor/appointments";
    }
    @org.springframework.web.bind.annotation.PostMapping("/{id}/start")
    @org.springframework.transaction.annotation.Transactional
    public String start(@org.springframework.web.bind.annotation.PathVariable Long id, Authentication auth, org.springframework.web.servlet.mvc.support.RedirectAttributes redirect) {
        var doctorId=appointments.findDoctorId(id).orElse(null);
        if(doctorId==null || doctors.lockById(doctorId).isEmpty()) throw new AccessDeniedException("Приём недоступен.");
        var a=appointments.lockById(id).orElse(null);
        boolean admin=auth.getAuthorities().stream().anyMatch(x -> "ROLE_ADMIN".equals(x.getAuthority()));
        if(a==null || (!admin && !auth.getName().equals(a.getDoctor().getUsername()))) throw new AccessDeniedException("Приём недоступен.");
        if(!"Ожидает".equals(a.getStatus()) || a.getArrivedAt()==null || a.getStartedAt()!=null || LocalDateTime.now().isBefore(a.getArrivedAt())) {
            redirect.addFlashAttribute("error","Сначала необходимо отметить прибытие пациента.");
        } else if (appointments.existsByDoctor_IdAndStatus(doctorId,"На приёме")) {
            redirect.addFlashAttribute("error","Сначала завершите текущий приём.");
        } else { a.setStartedAt(LocalDateTime.now()); a.setStatus("На приёме"); appointments.save(a); redirect.addFlashAttribute("success","Начало приёма зафиксировано."); }
        return "redirect:/doctor/appointments";
    }
    @org.springframework.web.bind.annotation.PostMapping("/{id}/finish")
    @org.springframework.transaction.annotation.Transactional
    public String finish(@org.springframework.web.bind.annotation.PathVariable Long id, Authentication auth, org.springframework.web.servlet.mvc.support.RedirectAttributes redirect) {
        var doctorId=appointments.findDoctorId(id).orElse(null);
        if(doctorId==null || doctors.lockById(doctorId).isEmpty()) throw new AccessDeniedException("Приём недоступен.");
        var a=appointments.lockById(id).orElse(null);
        boolean admin=auth.getAuthorities().stream().anyMatch(x -> "ROLE_ADMIN".equals(x.getAuthority()));
        if(a==null || (!admin && !auth.getName().equals(a.getDoctor().getUsername()))) throw new AccessDeniedException("Приём недоступен.");
        if(!"На приёме".equals(a.getStatus())) redirect.addFlashAttribute("error","Приём ещё не начат.");
        else { a.setStatus("Завершён"); appointments.save(a); redirect.addFlashAttribute("success","Приём завершён."); }
        return "redirect:/doctor/appointments";
    }
}
