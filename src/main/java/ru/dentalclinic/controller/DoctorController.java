package ru.dentalclinic.controller;

import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.dentalclinic.entity.Doctor;
import ru.dentalclinic.repository.DoctorRepository;
import ru.dentalclinic.repository.ServiceItemRepository;
import ru.dentalclinic.service.DoctorPhotoStorageService;

import java.io.IOException;

@Controller
@RequestMapping("/doctors")
public class DoctorController {
    private final DoctorRepository repository;
    private final DoctorPhotoStorageService photos;
    private final ServiceItemRepository services;
    public DoctorController(DoctorRepository repository, DoctorPhotoStorageService photos, ServiceItemRepository services) { this.repository = repository; this.photos = photos; this.services = services; }

    @InitBinder("doctor")
    public void bindDoctor(org.springframework.web.bind.WebDataBinder binder) { binder.setAllowedFields("id", "fullName", "specialization", "phone", "email", "visitPrice"); }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute("doctors", q.isBlank() ? repository.findAll(Sort.by("fullName"))
            : repository.findByFullNameContainingIgnoreCaseOrSpecializationContainingIgnoreCase(q, q));
        model.addAttribute("q", q);
        return "doctors/list";
    }
    @GetMapping("/new")
    public String create() { return "redirect:/admin/doctors/new"; }

    @PostMapping
    public String save(@Valid @ModelAttribute Doctor doctor, BindingResult result,
                       @RequestParam(name = "photo", required = false) MultipartFile photo,
                       @RequestParam(name = "removePhoto", defaultValue = "false") boolean removePhoto,
                       Model model, RedirectAttributes redirect, Authentication authentication) {
        Doctor existing = doctor.getId() == null ? null : repository.findById(doctor.getId()).orElse(null);
        if (doctor.getId() != null && existing == null) {
            redirect.addFlashAttribute("error", "Врач не найден.");
            return "redirect:/doctors";
        }
        String oldPhoto = existing == null ? null : existing.getPhotoUrl();
        boolean admin = authentication != null && authentication.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        // Photo changes are enforced on the server: hiding the upload control is not a security boundary.
        doctor.setPhotoUrl(oldPhoto);
        doctor.setUsername(existing == null ? null : existing.getUsername());
        if (doctor.getSpecialization()!=null) doctor.setSpecialization(doctor.getSpecialization().trim());
        if (doctor.getVisitPrice()==null) result.rejectValue("visitPrice","required","Укажите стоимость приёма.");
        if (doctor.getId()==null) {redirect.addFlashAttribute("error","Создайте врача вместе с аккаунтом.");return "redirect:/admin/doctors/new";}
        if (result.hasErrors()) { addSpecializations(model); return "doctors/form"; }
        String uploaded = null;
        try {
            if (admin && photo != null && !photo.isEmpty()) {
                uploaded = photos.store(photo);
                doctor.setPhotoUrl(uploaded);
            } else if (admin && removePhoto) doctor.setPhotoUrl(null);
            repository.save(doctor);
            if (oldPhoto != null && !oldPhoto.equals(doctor.getPhotoUrl())) photos.delete(oldPhoto);
            redirect.addFlashAttribute("success", "Профиль врача сохранён.");
            return "redirect:/doctors";
        } catch (IllegalArgumentException | IOException ex) {
            if (uploaded != null) photos.delete(uploaded);
            model.addAttribute("photoError", ex.getMessage());
            addSpecializations(model);
            return "doctors/form";
        }
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("doctor", repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Врач не найден")));
        addSpecializations(model);
        return "doctors/form";
    }
    private void addSpecializations(Model model) {
        model.addAttribute("specializations", services.findAll(Sort.by("name")).stream()
            .map(ru.dentalclinic.entity.ServiceItem::getName).toList());
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        var doctor = repository.findById(id);
        if (doctor.isEmpty()) redirect.addFlashAttribute("error", "Врач не найден.");
        else if (doctor.get().getUsername()!=null) redirect.addFlashAttribute("error", "Сначала администратор должен отвязать учётную запись врача.");
        else { repository.delete(doctor.get()); photos.delete(doctor.get().getPhotoUrl()); redirect.addFlashAttribute("success", "Врач удалён."); }
        return "redirect:/doctors";
    }
}
