package ru.dentalclinic.controller;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.dentalclinic.entity.Appointment;
import ru.dentalclinic.entity.Patient;
import ru.dentalclinic.repository.*;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.ResponseBody;
@Controller
@RequestMapping("/portal")
public class PatientPortalController {
    private final PatientRepository patients;
    private final AppointmentRepository appointments;
    private final DoctorRepository doctors;
    private final ServiceItemRepository services;
    private final ScheduleSlotRepository slots;
    public PatientPortalController(PatientRepository p, AppointmentRepository a, DoctorRepository d, ServiceItemRepository s, ScheduleSlotRepository slots){
        patients=p; appointments=a; doctors=d; services=s; this.slots=slots;
    }
    @InitBinder("form")
    public void bindForm(org.springframework.web.bind.WebDataBinder binder){
        if (binder.getTarget() instanceof ProfileForm) binder.setAllowedFields("fullName","birthDate","phone","email","address");
        else if (binder.getTarget() instanceof AppointmentForm) binder.setAllowedFields("doctorId","appointmentDateTime","notes");
    }
    @GetMapping public String dashboard(Authentication auth, Model model){
        Patient patient=currentPatient(auth);
        var all=appointments.findByPatientOrderByAppointmentDateTimeDesc(patient);
        var upcoming=all.stream().filter(a -> "Ожидает".equals(a.getStatus()) || "На приёме".equals(a.getStatus()) || ("Запланирован".equals(a.getStatus()) && a.getAppointmentDateTime().isAfter(LocalDateTime.now()))).toList();
        var history=all.stream().filter(a -> !upcoming.contains(a)).toList();
        model.addAttribute("patient",patient); model.addAttribute("upcomingAppointments",upcoming);
        model.addAttribute("historyAppointments",history); model.addAttribute("upcomingCount",upcoming.size());
        model.addAttribute("clinicDoctors", doctors.findAll(org.springframework.data.domain.Sort.by("fullName")));
        return "portal/dashboard";
    }
    @GetMapping("/appointments/new") public String newAppointment(Authentication auth, Model model){
        model.addAttribute("patient",currentPatient(auth));
        model.addAttribute("doctors",doctors.findAll(org.springframework.data.domain.Sort.by("fullName")));

        model.addAttribute("minDate", LocalDate.now());
        model.addAttribute("form",new AppointmentForm()); return "portal/appointment-form";
    }
    @GetMapping("/availability/month")
    @ResponseBody
    public List<Map<String, Object>> monthAvailability(@RequestParam Long doctorId,
            @RequestParam int year, @RequestParam int month) {
        if (year < 1900 || year > 9998 || month < 1 || month > 12) return List.of();
        LocalDate first = LocalDate.of(year, month, 1);
        LocalDateTime from = first.atStartOfDay();
        LocalDateTime to = first.plusMonths(1).atStartOfDay();
        var doctor = doctors.findById(doctorId).orElse(null);
        if (doctor == null || doctor.getVisitPrice()==null) return List.of();
        java.util.Map<LocalDate, Long> counts = new java.util.LinkedHashMap<>();
        for (var slot : slots.findByDoctor_IdAndStartsAtBetweenOrderByStartsAt(doctorId, from, to)) {
            if (!slot.getStartsAt().isBefore(to) || !slot.getStartsAt().isAfter(LocalDateTime.now())) continue;
            boolean free = !appointments.doctorBusy(doctorId, slot.getStartsAt(), -1L);
            if (free) counts.merge(slot.getStartsAt().toLocalDate(), 1L, Long::sum);
        }
        return counts.entrySet().stream().map(entry -> Map.<String,Object>of(
                "date", entry.getKey().toString(), "availableCount", entry.getValue())).toList();
    }

    @GetMapping("/availability")
    @ResponseBody
    public List<Map<String, Object>> availability(@RequestParam Long doctorId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (date.getYear() < 1900 || date.getYear() > 9998 || date.isBefore(LocalDate.now()) || doctors.findById(doctorId).filter(d -> d.getVisitPrice()!=null).isEmpty()) return List.of();
        LocalDateTime from=date.atStartOfDay(), to=date.plusDays(1).atStartOfDay();
        return slots.findByDoctor_IdAndStartsAtBetweenOrderByStartsAt(doctorId, from, to).stream()
                .filter(slot -> slot.getStartsAt().isBefore(to) && slot.getStartsAt().isAfter(LocalDateTime.now()))
                .map(slot -> {
                    boolean free=!appointments.doctorBusy(doctorId, slot.getStartsAt(), -1L);
                    return Map.<String,Object>of("time", slot.getStartsAt().toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                            "available", free, "endTime", slot.getEndsAt().toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")));
                }).toList();
    }

    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/appointments")
    public String create(Authentication auth,@Valid @ModelAttribute("form") AppointmentForm form,
                         BindingResult result,Model model,RedirectAttributes redirect){
        Patient patient=currentPatient(auth);
        var doctor=form.getDoctorId()==null?null:doctors.lockById(form.getDoctorId()).orElse(null);
        if(patients.lockById(patient.getId()).isEmpty()) throw new java.util.NoSuchElementException("Профиль не найден.");
        if(doctor==null) result.rejectValue("doctorId","doctor.invalid","Выберите врача из списка.");
        else if(doctor.getVisitPrice()==null) result.rejectValue("doctorId","doctor.price","Стоимость приёма ещё не установлена.");
        if(form.getAppointmentDateTime()==null || form.getAppointmentDateTime().getYear()>9998 || !form.getAppointmentDateTime().isAfter(LocalDateTime.now())) {
            result.rejectValue("appointmentDateTime","date.future","Выберите дату и время в будущем.");
        } else if (doctor != null) {
            LocalDateTime requested=form.getAppointmentDateTime();
            if (appointments.patientBusy(patient.getId(), requested, -1L)) result.rejectValue("appointmentDateTime", "patient.busy", "У вас уже есть запись на это время.");
            boolean published=slots.existsByDoctor_IdAndStartsAt(doctor.getId(), requested);
            if (!published) result.rejectValue("appointmentDateTime","slot.unavailable","Это время отсутствует в расписании врача. Выберите доступный интервал.");
            if (appointments.doctorBusy(doctor.getId(), requested, -1L))
                result.rejectValue("appointmentDateTime","slot.busy","Это время уже занято. Выберите другое.");
        }
        if(result.hasErrors()){
            model.addAttribute("patient",patient);
            model.addAttribute("doctors",doctors.findAll(org.springframework.data.domain.Sort.by("fullName")));

            model.addAttribute("minDate", LocalDate.now());
            return "portal/appointment-form";
        }
        Appointment a=new Appointment(); a.setPatient(patient); a.setDoctor(doctor); a.setVisitPrice(doctor.getVisitPrice());
        a.setAppointmentDateTime(form.getAppointmentDateTime()); a.setNotes(form.getNotes()); a.setStatus("Запланирован");
        appointments.save(a);
        redirect.addFlashAttribute("success","Вы успешно записаны на приём. Информация доступна в личном кабинете.");
        return "redirect:/portal";
    }
    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/appointments/{id}/cancel")
    public String cancel(@PathVariable Long id,Authentication auth,RedirectAttributes redirect){
        Patient patient=currentPatient(auth); Appointment a=appointments.lockById(id).orElse(null);
        if(a==null || !a.getPatient().getId().equals(patient.getId())){
            redirect.addFlashAttribute("error","Запись не найдена."); return "redirect:/portal";
        }
        if(!a.getAppointmentDateTime().isAfter(LocalDateTime.now()) || !"Запланирован".equals(a.getStatus())){
            redirect.addFlashAttribute("error","Эту запись уже нельзя отменить."); return "redirect:/portal";
        }
        a.setStatus("Отменён"); appointments.save(a);
        redirect.addFlashAttribute("success","Запись отменена."); return "redirect:/portal";
    }
    @GetMapping("/profile")
    public String profile(Authentication auth, Model model) {
        Patient p = currentPatient(auth);
        ProfileForm form = new ProfileForm();
        form.setFullName(p.getFullName()); form.setBirthDate(p.getBirthDate());
        form.setPhone(p.getPhone()); form.setEmail(p.getEmail()); form.setAddress(p.getAddress());
        model.addAttribute("form", form);
        model.addAttribute("policyNumber",p.getPolicyNumber());
        return "portal/profile";
    }
    @PostMapping("/profile")
    @org.springframework.transaction.annotation.Transactional
    public String updateProfile(Authentication auth, @Valid @ModelAttribute("form") ProfileForm form,
                                BindingResult errors, RedirectAttributes redirect, Model model) {
        Patient p = patients.lockById(currentPatient(auth).getId()).orElseThrow();
        if (errors.hasErrors()) {model.addAttribute("policyNumber",p.getPolicyNumber()); return "portal/profile";}
        p.setFullName(form.getFullName().trim()); p.setBirthDate(form.getBirthDate());
        p.setPhone(form.getPhone()); p.setEmail(form.getEmail()); p.setAddress(form.getAddress());
        patients.save(p);
        redirect.addFlashAttribute("success", "Профиль обновлён.");
        return "redirect:/portal";
    }
    private Patient currentPatient(Authentication auth){
        return patients.findByUsername(auth.getName()).orElseThrow(()->new java.util.NoSuchElementException("Не найдена карточка пациента для учётной записи."));
    }
}
