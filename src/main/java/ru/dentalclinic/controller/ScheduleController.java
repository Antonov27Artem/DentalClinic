package ru.dentalclinic.controller;

import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.dentalclinic.entity.ScheduleSlot;
import ru.dentalclinic.entity.Doctor;
import ru.dentalclinic.repository.AppointmentRepository;
import ru.dentalclinic.repository.DoctorRepository;
import ru.dentalclinic.repository.ScheduleSlotRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Controller
@RequestMapping("/schedule")
public class ScheduleController {
    private final ScheduleSlotRepository slots;
    private final DoctorRepository doctors;
    private final AppointmentRepository appointments;
    public ScheduleController(ScheduleSlotRepository slots, DoctorRepository doctors, AppointmentRepository appointments) {
        this.slots=slots; this.doctors=doctors; this.appointments=appointments;
    }

    @GetMapping
    public String index(Authentication auth, Model model) {
        boolean admin = isAdmin(auth) || isRegistrar(auth);
        boolean allDoctors = admin || isRegistrar(auth);
        var ownDoctor = admin ? null : doctors.findByUsername(auth.getName()).orElse(null);
        List<ScheduleSlot> items = allDoctors ? slots.findAllByOrderByStartsAtDesc()
                : ownDoctor == null ? List.of() : slots.findByDoctor_IdOrderByStartsAtDesc(ownDoctor.getId());
        model.addAttribute("slots", items);
        model.addAttribute("admin", admin);
        model.addAttribute("allDoctors", allDoctors);
        model.addAttribute("canManage", admin || auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_DOCTOR".equals(a.getAuthority())));
        List<Doctor> doctorList = allDoctors ? doctors.findAll(Sort.by("fullName"))
                : ownDoctor == null ? List.of() : List.of(ownDoctor);
        model.addAttribute("doctors", doctorList);
        java.util.Map<Long, List<ScheduleSlot>> scheduleByDoctor = new java.util.LinkedHashMap<>();
        for (var d : doctorList) {
            scheduleByDoctor.put(d.getId(), items.stream()
                    .filter(slot -> slot.getDoctor().getId().equals(d.getId()))
                    .sorted(java.util.Comparator.comparing(ScheduleSlot::getStartsAt))
                    .toList());
        }
        model.addAttribute("scheduleByDoctor", scheduleByDoctor);
        model.addAttribute("form", new ScheduleForm());
        model.addAttribute("today", LocalDate.now());
        return "schedule/index";
    }

    @PostMapping
    @Transactional
    public String create(Authentication auth, @Valid @ModelAttribute("form") ScheduleForm form,
                         BindingResult result, Model model, RedirectAttributes redirect) {
        boolean admin = isAdmin(auth) || isRegistrar(auth);
        var doctor = admin ? (form.getDoctorId() == null ? null : doctors.findById(form.getDoctorId()).orElse(null))
                : doctors.findByUsername(auth.getName()).orElse(null);
        if (doctor == null) result.rejectValue("doctorId", "doctor.required", "Не удалось определить врача. Обратитесь к администратору.");
        if (form.getDate() != null && (form.getDate().isBefore(LocalDate.now()) || form.getDate().getYear() > 9998)) result.rejectValue("date", "date.range", "Выберите допустимую будущую дату.");
        if (form.getStartTime() != null && (form.getStartTime().getSecond()!=0 || form.getStartTime().getNano()!=0)) result.rejectValue("startTime", "time.precision", "Укажите время с точностью до минуты.");
        if (form.getEndTime() != null && (form.getEndTime().getSecond()!=0 || form.getEndTime().getNano()!=0)) result.rejectValue("endTime", "time.precision", "Укажите время с точностью до минуты.");
        if (form.getStartTime() != null && form.getEndTime() != null && !form.getEndTime().isAfter(form.getStartTime())) result.rejectValue("endTime", "time.range", "Время окончания должно быть позже времени начала.");
        // По требованиям клиники продолжительность каждого приёма фиксирована: 60 минут.
        form.setSlotMinutes(60);
        if (!result.hasErrors() && form.getDate()!=null && form.getStartTime()!=null && form.getEndTime()!=null) {
            if (doctors.lockById(doctor.getId()).isEmpty()) {
                redirect.addFlashAttribute("error", "Врач не найден. Обновите страницу.");
                return "redirect:/schedule";
            }
            LocalDateTime start = LocalDateTime.of(form.getDate(), form.getStartTime());
            LocalDateTime end = LocalDateTime.of(form.getDate(), form.getEndTime());
            if (start.isBefore(LocalDateTime.now())) result.rejectValue("startTime", "time.past", "Начало расписания должно быть в будущем.");
            if (start.plusMinutes(form.getSlotMinutes()).isAfter(end)) result.rejectValue("endTime", "time.short", "Период должен вмещать хотя бы один приём.");
            if (!result.hasErrors()) {
                int created=0;
                for (LocalDateTime cursor=start; !cursor.plusMinutes(form.getSlotMinutes()).isAfter(end); cursor=cursor.plusMinutes(form.getSlotMinutes())) {
                    LocalDateTime slotEnd=cursor.plusMinutes(form.getSlotMinutes());
                    if (slots.overlaps(doctor.getId(), cursor, slotEnd) || appointments.doctorBusy(doctor.getId(),cursor,-1L)) continue;
                    ScheduleSlot slot=new ScheduleSlot(); slot.setDoctor(doctor); slot.setStartsAt(cursor); slot.setEndsAt(slotEnd); slots.save(slot); created++;
                }
                redirect.addFlashAttribute(created > 0 ? "success" : "error", created > 0
                        ? "Добавлено временных интервалов: " + created + "." : "Новые интервалы не добавлены: время пересекается с существующим расписанием.");
                return "redirect:/schedule";
            }
        }
        List<ScheduleSlot> items = admin ? slots.findAllByOrderByStartsAtDesc()
                : doctor == null ? List.of() : slots.findByDoctor_IdOrderByStartsAtDesc(doctor.getId());
        List<Doctor> doctorList = admin ? doctors.findAll(Sort.by("fullName"))
                : doctor == null ? List.of() : List.of(doctor);
        model.addAttribute("slots", items);
        model.addAttribute("admin", admin);
        model.addAttribute("allDoctors", admin);
        model.addAttribute("canManage", true);
        model.addAttribute("doctors", doctorList);
        java.util.Map<Long, List<ScheduleSlot>> scheduleByDoctor = new java.util.LinkedHashMap<>();
        for (var d : doctorList) scheduleByDoctor.put(d.getId(), items.stream()
                .filter(slot -> slot.getDoctor().getId().equals(d.getId()))
                .sorted(java.util.Comparator.comparing(ScheduleSlot::getStartsAt)).toList());
        model.addAttribute("scheduleByDoctor", scheduleByDoctor);
        model.addAttribute("today", LocalDate.now());
        return "schedule/index";
    }

    @PostMapping("/{id}/delete")
    @Transactional
    public String delete(@PathVariable Long id, Authentication auth, RedirectAttributes redirect) {
        var doctorId=slots.findDoctorId(id).orElse(null);
        if (doctorId != null) doctors.lockById(doctorId);
        var slot=slots.findById(id).orElse(null);
        if (slot==null) { redirect.addFlashAttribute("error", "Временной интервал не найден."); return "redirect:/schedule"; }
        if (!isAdmin(auth) && !isRegistrar(auth) && !auth.getName().equals(slot.getDoctor().getUsername())) {
            redirect.addFlashAttribute("error", "Вы можете управлять только собственным расписанием."); return "redirect:/schedule";
        }
        if (appointments.doctorBusy(slot.getDoctor().getId(), slot.getStartsAt(), -1L)) {
            redirect.addFlashAttribute("error", "Нельзя удалить интервал, на который уже есть запись пациента."); return "redirect:/schedule";
        }
        slots.delete(slot); redirect.addFlashAttribute("success", "Свободный интервал удалён."); return "redirect:/schedule";
    }

    /** Перенос свободного часового интервала без изменения врача. */
    @PostMapping("/{id}/move")
    @Transactional
    public String move(@PathVariable Long id, Authentication auth,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) LocalDateTime startsAt,
            RedirectAttributes redirect) {
        var doctorId = slots.findDoctorId(id).orElse(null);
        var doctor = doctorId == null ? null : doctors.lockById(doctorId).orElse(null);
        var slot = slots.findById(id).orElse(null);
        if (slot == null || doctor == null) { redirect.addFlashAttribute("error", "Интервал не найден."); return "redirect:/schedule"; }
        if (!isAdmin(auth) && !isRegistrar(auth) && !auth.getName().equals(doctor.getUsername()))
            throw new org.springframework.security.access.AccessDeniedException("Недостаточно прав");
        if (appointments.doctorBusy(doctor.getId(), slot.getStartsAt(), -1L) || !startsAt.isAfter(LocalDateTime.now()) || startsAt.getYear()>9998 || startsAt.getSecond()!=0 || startsAt.getNano()!=0 || !startsAt.toLocalDate().equals(startsAt.plusMinutes(60).toLocalDate()) || appointments.doctorBusy(doctor.getId(),startsAt,-1L) || slots.overlapsExcept(doctor.getId(), startsAt, startsAt.plusMinutes(60), id)) {
            redirect.addFlashAttribute("error", "Перенос невозможен: интервал занят, дата прошла или новое время пересекается с расписанием.");
        } else {
            slot.setStartsAt(startsAt); slot.setEndsAt(startsAt.plusMinutes(60)); slots.save(slot);
            redirect.addFlashAttribute("success", "Интервал перенесён.");
        }
        return "redirect:/schedule";
    }

    private boolean isRegistrar(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_REGISTRAR".equals(a.getAuthority()));
    }

    private boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
