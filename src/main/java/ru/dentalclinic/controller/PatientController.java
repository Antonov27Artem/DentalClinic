package ru.dentalclinic.controller;

import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.security.core.Authentication;
import ru.dentalclinic.repository.DoctorRepository;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.dentalclinic.entity.Patient;
import ru.dentalclinic.repository.PatientRepository;

@Controller
@RequestMapping("/patients")
public class PatientController {
    private final PatientRepository repository;
    private final DoctorRepository doctors;
    public PatientController(PatientRepository repository, DoctorRepository doctors) {
        this.repository = repository; this.doctors = doctors;
    }

    @InitBinder("patient")
    public void bindPatient(org.springframework.web.bind.WebDataBinder binder) { binder.setAllowedFields("id", "fullName", "birthDate", "phone", "email", "address", "policyNumber"); }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "fullName") String sort,
                       @RequestParam(required=false) @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate birthDate,
                       Model model, Authentication authentication) {
        boolean doctorRole = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_DOCTOR".equals(a.getAuthority()));
        var patients = doctorRole
            ? doctors.findByUsername(authentication.getName())
                .map(d -> q.isBlank() ? repository.findDistinctPatientsByDoctorId(d.getId())
                                      : repository.searchPatientsByDoctorId(d.getId(), q))
                .orElse(java.util.List.of())
            : (q.isBlank()
                ? repository.findAll(Sort.by(Sort.Direction.ASC, allowedSort(sort)))
                : repository.findByFullNameContainingIgnoreCase(q));
        java.util.Comparator<Patient> comparator = switch (allowedSort(sort)) {
            case "birthDate" -> java.util.Comparator.comparing(Patient::getBirthDate, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()));
            case "id" -> java.util.Comparator.comparing(Patient::getId);
            default -> java.util.Comparator.comparing(Patient::getFullName, String.CASE_INSENSITIVE_ORDER);
        };
        patients = patients.stream().filter(p -> birthDate == null || birthDate.equals(p.getBirthDate())).sorted(comparator).toList();
        model.addAttribute("birthDate", birthDate);
        model.addAttribute("sort", allowedSort(sort));
        model.addAttribute("doctorView", doctorRole);
        model.addAttribute("patients", patients);
        var suggestionPatients = doctorRole
                ? doctors.findByUsername(authentication.getName())
                    .map(d -> repository.findDistinctPatientsByDoctorId(d.getId())).orElse(java.util.List.of())
                : repository.findAll(Sort.by("fullName"));
        model.addAttribute("patientSuggestions", suggestionPatients.stream().map(Patient::getFullName).distinct().toList());
        model.addAttribute("q", q);
        return "patients/list";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("patient", new Patient());
        model.addAttribute("pageTitle", "Добавление пациента");
        return "patients/form";
    }

    private static final String POLICY_ERROR = "Введите ровно 16 цифр (0–9), без пробелов, букв и других символов.";

    private static boolean validPolicy(String number) {
        return number == null || number.isEmpty() || number.matches("[0-9]{16}");
    }

    @GetMapping("/{id}/policy")
    public String policyForm(@PathVariable Long id, Model model) {
        Patient patient = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Пациент не найден"));
        model.addAttribute("patient", patient);
        model.addAttribute("policyNumber", patient.getPolicyNumber());
        return "patients/policy";
    }

    @PostMapping("/{id}/policy")
    @org.springframework.transaction.annotation.Transactional
    public String savePolicy(@PathVariable Long id, @RequestParam String policyNumber,
                             Model model, RedirectAttributes redirect) {
        Patient patient = repository.lockById(id).orElseThrow(() -> new IllegalArgumentException("Пациент не найден"));
        if (!validPolicy(policyNumber)) {
            model.addAttribute("patient", patient);
            model.addAttribute("policyNumber", policyNumber);
            model.addAttribute("policyError", POLICY_ERROR);
            return "patients/policy";
        }
        patient.setPolicyNumber(policyNumber);
        repository.save(patient);
        redirect.addFlashAttribute("success", "Полис сохранён.");
        return "redirect:/medical-records/" + id;
    }

    @PostMapping
    @org.springframework.transaction.annotation.Transactional
    public String save(@Valid @ModelAttribute Patient patient, BindingResult result, Model model,
                       RedirectAttributes redirect) {
        if (!validPolicy(patient.getPolicyNumber())) {
            result.rejectValue("policyNumber", "policy.format", POLICY_ERROR);
        }
        if (result.hasErrors()) {
            model.addAttribute("pageTitle", patient.getId() == null ? "Добавление пациента" : "Редактирование пациента");
            return "patients/form";
        }
        if (patient.getId() != null) {
            var existing = repository.lockById(patient.getId()).orElseThrow();
            patient.setUsername(existing.getUsername());
        } else patient.setUsername(null);
        repository.save(patient);
        redirect.addFlashAttribute("success", "Данные пациента сохранены.");
        return "redirect:/patients";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Patient patient = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Пациент не найден"));
        model.addAttribute("patient", patient);
        model.addAttribute("pageTitle", "Редактирование пациента");
        return "patients/form";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        if (!repository.existsById(id)) {
            redirect.addFlashAttribute("error", "Пациент не найден.");
        } else {
            if (repository.findById(id).map(p -> p.getUsername()!=null).orElse(false)) { redirect.addFlashAttribute("error", "Сначала администратор должен отвязать учётную запись."); return "redirect:/patients"; }
            repository.deleteById(id);
            redirect.addFlashAttribute("success", "Пациент удалён.");
        }
        return "redirect:/patients";
    }

    private String allowedSort(String sort) {
        return switch (sort) {
            case "birthDate" -> "birthDate";
            case "id" -> "id";
            default -> "fullName";
        };
    }
}
