
package ru.dentalclinic.controller;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import ru.dentalclinic.repository.DoctorRepository;
import ru.dentalclinic.repository.ServiceItemRepository;
@Controller
@RequestMapping("/clinic")
public class ClinicController {
    private final DoctorRepository doctors; private final ServiceItemRepository services;
    public ClinicController(DoctorRepository doctors, ServiceItemRepository services) { this.doctors=doctors; this.services=services; }
    @GetMapping public String information(Model model) {
        model.addAttribute("doctors", doctors.findAll(Sort.by("fullName")));
        model.addAttribute("services", services.findAll(Sort.by("name")));
        model.addAttribute("clinicAddress", "Уточняйте в регистратуре");
        model.addAttribute("clinicPhone", "+7 (916) 906-88-08");
        model.addAttribute("clinicHours", "Уточняйте в регистратуре");
        return "clinic";
    }
}
