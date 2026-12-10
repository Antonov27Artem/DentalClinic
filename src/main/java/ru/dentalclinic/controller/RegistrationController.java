package ru.dentalclinic.controller;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import ru.dentalclinic.service.PatientRegistrationService;
@Controller
public class RegistrationController {
    private final PatientRegistrationService service;
    public RegistrationController(PatientRegistrationService service){this.service=service;}
    @GetMapping("/register") public String form(Model model){model.addAttribute("form",new RegistrationForm());return "register";}
    @GetMapping("/reception/register") public String staffForm(Model model){ model.addAttribute("form",new RegistrationForm()); model.addAttribute("staff",true); return "register"; }
    @PostMapping("/reception/register") public String staffRegister(@Valid @ModelAttribute("form") RegistrationForm form, BindingResult result, Model model, org.springframework.web.servlet.mvc.support.RedirectAttributes redirect){
        model.addAttribute("staff",true);
        if(result.hasErrors()) return "register";
        try { service.register(form); redirect.addFlashAttribute("success","Учётная запись пациента создана."); return "redirect:/reception"; }
        catch(IllegalArgumentException ex){model.addAttribute("registrationError",ex.getMessage());return "register";}
    }
    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegistrationForm form, BindingResult result, Model model){
        if(result.hasErrors()) return "register";
        try { service.register(form); return "redirect:/login?registered"; }
        catch(IllegalArgumentException ex){model.addAttribute("registrationError",ex.getMessage());return "register";}
    }
}
