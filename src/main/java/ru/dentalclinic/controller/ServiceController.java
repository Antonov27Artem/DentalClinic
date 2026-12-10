package ru.dentalclinic.controller;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import ru.dentalclinic.repository.DoctorRepository;
@Controller
@RequestMapping("/services")
public class ServiceController {
    private final DoctorRepository doctors;
    public ServiceController(DoctorRepository doctors){this.doctors=doctors;}
    @GetMapping public String list(Model model){model.addAttribute("doctors",doctors.findAll(Sort.by("fullName")));return "services/list";}
    @GetMapping("/new") public String create(){return "redirect:/admin/doctors/new";}
    @GetMapping("/{id}/edit") public String edit(@PathVariable Long id){return "redirect:/doctors/"+id+"/edit";}
}
