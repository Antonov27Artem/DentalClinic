package ru.dentalclinic.controller;

import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.dentalclinic.entity.Doctor;
import ru.dentalclinic.service.DoctorPhotoStorageService;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.io.IOException;
import ru.dentalclinic.repository.DoctorRepository;
import ru.dentalclinic.repository.ServiceItemRepository;

@Controller
@RequestMapping("/admin/doctors")
public class DoctorAccountController {
    private final JdbcUserDetailsManager users;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final DoctorRepository doctors;
    private final ServiceItemRepository services;
    private final DoctorPhotoStorageService photos;
    public DoctorAccountController(JdbcUserDetailsManager users, PasswordEncoder encoder, JdbcTemplate jdbc,
                                   DoctorRepository doctors, ServiceItemRepository services, DoctorPhotoStorageService photos) {
        this.users=users; this.encoder=encoder; this.jdbc=jdbc; this.doctors=doctors; this.services=services; this.photos=photos;
    }

    @GetMapping("/new")
    public String form(Model model) {
        model.addAttribute("form", new DoctorAccountForm());
        model.addAttribute("specializations", services.findAll(Sort.by("name")).stream().map(s -> s.getName()).toList());
        return "doctors/account-form";
    }

    @PostMapping
    @org.springframework.transaction.annotation.Transactional
    public String create(@Valid @ModelAttribute("form") DoctorAccountForm form, BindingResult result,
                         @RequestParam(name = "photo", required = false) MultipartFile photo,
                         Model model, RedirectAttributes redirect) {
        if (form.getPassword()!=null && !form.getPassword().equals(form.getConfirmPassword()))
            result.rejectValue("confirmPassword", "password.mismatch", "Пароли не совпадают.");
        if (form.getUsername()!=null && (jdbc.queryForObject("select count(*) from users where lower(username)=lower(?)",Long.class,form.getUsername().trim())>0 || jdbc.queryForObject("select count(*) from retired_usernames where lower(username)=lower(?)",Long.class,form.getUsername().trim())>0))
            result.rejectValue("username", "username.exists", "Этот логин уже используется.");
        if(form.getPassword()!=null && form.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) result.rejectValue("password","length","Пароль не должен превышать 72 байта UTF-8.");
        if (result.hasErrors()) {
            model.addAttribute("specializations", services.findAll(Sort.by("name")).stream().map(s -> s.getName()).toList());
            return "doctors/account-form";
        }
        String uploaded;
        try {
            uploaded = photos.store(photo);
        } catch (IllegalArgumentException | IOException ex) {
            model.addAttribute("photoError", ex.getMessage());
            model.addAttribute("specializations", services.findAll(Sort.by("name")).stream().map(s -> s.getName()).toList());
            return "doctors/account-form";
        }
        if (uploaded != null) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) photos.delete(uploaded);
                }
            });
        }
        String username=form.getUsername().trim().toLowerCase(java.util.Locale.ROOT);
        var account=User.withUsername(username).password(encoder.encode(form.getPassword())).roles("DOCTOR").disabled(false).build();
        users.createUser(account);
        Doctor doctor=new Doctor(); doctor.setFullName(form.getFullName().trim());
        doctor.setSpecialization(form.getSpecialization().trim());
        doctor.setVisitPrice(form.getVisitPrice());
        doctor.setPhone(form.getPhone()); doctor.setEmail(form.getEmail()); doctor.setUsername(username);
        doctor.setPhotoUrl(uploaded);
        doctors.saveAndFlush(doctor);
        jdbc.update("UPDATE users SET display_name = ? WHERE username = ?", doctor.getFullName(), username);
        redirect.addFlashAttribute("success", "Профиль и аккаунт врача «" + doctor.getFullName() + "» созданы. Врач может войти под логином " + username + ".");
        return "redirect:/doctors";
    }
}
