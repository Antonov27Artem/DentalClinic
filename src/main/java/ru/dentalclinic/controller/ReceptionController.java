package ru.dentalclinic.controller;

import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.dentalclinic.repository.*;
import ru.dentalclinic.entity.Appointment;
import java.time.LocalDateTime;
import org.springframework.data.domain.Sort;

/** Регистратура: запись по опубликованному расписанию и регистрация прибытия. */
@Controller
@RequestMapping("/reception")
public class ReceptionController {
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final ScheduleSlotRepository slots;
    private final AppointmentRepository appointments;
    private final NotificationReadRepository reads;
    public ReceptionController(PatientRepository patients, DoctorRepository doctors, ScheduleSlotRepository slots, AppointmentRepository appointments, NotificationReadRepository reads) {
        this.patients=patients; this.doctors=doctors; this.slots=slots; this.appointments=appointments; this.reads=reads;
    }
    @GetMapping
    public String index(Model model) {
        model.addAttribute("today", java.time.LocalDate.now());
        model.addAttribute("patients", patients.findAll(Sort.by("fullName")));
        model.addAttribute("doctors", doctors.findAll(Sort.by("fullName")));
        model.addAttribute("slots", slots.findAllByOrderByStartsAtDesc().stream()
                .filter(s -> s.getStartsAt().isAfter(LocalDateTime.now()))
                .filter(s -> !appointments.doctorBusy(s.getDoctor().getId(), s.getStartsAt(), -1L))
                .sorted(java.util.Comparator.comparing(ru.dentalclinic.entity.ScheduleSlot::getStartsAt)).toList());
        model.addAttribute("appointments", appointments.findByStatusNotOrderByAppointmentDateTimeAsc("Отменён"));
        return "reception/index";
    }
    @PostMapping("/book") @Transactional
    public String book(@RequestParam Long patientId, @RequestParam Long slotId, RedirectAttributes redirect) {
        var doctorId = slots.findDoctorId(slotId).orElse(null);
        if (doctorId == null) return fail(redirect,"Интервал не найден.");
        var doctor = doctors.lockById(doctorId).orElse(null);
        var patient = patients.lockById(patientId).orElse(null);
        var slot = slots.findById(slotId).orElse(null);
        if (doctor == null || patient == null || slot == null) return fail(redirect,"Данные не найдены.");
        if(doctor.getVisitPrice()==null) return fail(redirect,"Администратор ещё не установил стоимость приёма этого врача.");
        var start=slot.getStartsAt();
        if (!start.isAfter(LocalDateTime.now()) || appointments.doctorBusy(doctor.getId(), start, -1L) || appointments.patientBusy(patientId, start, -1L)) return fail(redirect,"Интервал недоступен или пациент уже записан на это время.");
        Appointment a=new Appointment(); a.setDoctor(doctor); a.setPatient(patient); a.setVisitPrice(doctor.getVisitPrice()); a.setAppointmentDateTime(start); appointments.save(a);
        redirect.addFlashAttribute("success","Пациент записан на приём."); return "redirect:/reception";
    }
    @PostMapping("/{id}/arrive") @Transactional
    public String arrive(@PathVariable Long id, RedirectAttributes redirect) {
        var a=appointments.lockById(id).orElse(null);
        if(a==null || !"Запланирован".equals(a.getStatus()) || a.getArrivedAt()!=null) return fail(redirect,"Прибытие можно отметить один раз для запланированного приёма.");
        a.setArrivedAt(LocalDateTime.now()); a.setStatus("Ожидает"); appointments.save(a);
        redirect.addFlashAttribute("success","Прибытие отмечено."); return "redirect:/reception";
    }
    @PostMapping("/{id}/cancel") @Transactional
    public String cancel(@PathVariable Long id, RedirectAttributes redirect) {
        var a=appointments.lockById(id).orElse(null);
        if(a==null || !("Запланирован".equals(a.getStatus()) || "Ожидает".equals(a.getStatus()))) return fail(redirect,"Отменить можно только запланированный или ожидающий приём.");
        a.setStatus("Отменён");
        redirect.addFlashAttribute("success","Приём отменён."); return "redirect:/reception";
    }
    @PostMapping("/{id}/reschedule") @Transactional
    public String reschedule(@PathVariable Long id, @RequestParam Long slotId, RedirectAttributes redirect) {
        // Перенос к тому же врачу: общий порядок блокировок врач -> пациент -> запись.
        var doctorId=appointments.findDoctorId(id).orElse(null);
        if(doctorId==null || doctors.lockById(doctorId).isEmpty()) return fail(redirect,"Приём не найден.");
        var patientId=appointments.findPatientId(id).orElse(null);
        if(patientId==null || patients.lockById(patientId).isEmpty()) return fail(redirect,"Приём не найден.");
        var a=appointments.lockById(id).orElse(null);
        var slot=slots.findById(slotId).orElse(null);
        if(a==null || slot==null || !doctorId.equals(slot.getDoctor().getId()) || !"Запланирован".equals(a.getStatus()) || a.getArrivedAt()!=null || !slot.getStartsAt().isAfter(LocalDateTime.now())) return fail(redirect,"Выберите будущий интервал того же врача для запланированного приёма.");
        var start=slot.getStartsAt();
        if(appointments.doctorBusy(doctorId,start,id) || appointments.patientBusy(a.getPatient().getId(),start,id)) return fail(redirect,"Интервал пересекается с другой записью.");
        a.setAppointmentDateTime(start);
        // Новое время снова отображается непрочитанным.
        reads.deleteByAppointmentId(id);
        redirect.addFlashAttribute("success","Приём перенесён."); return "redirect:/reception";
    }
    private String fail(RedirectAttributes redirect,String message) { redirect.addFlashAttribute("error",message); return "redirect:/reception"; }
}
