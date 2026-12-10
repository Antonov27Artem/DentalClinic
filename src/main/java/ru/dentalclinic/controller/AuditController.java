package ru.dentalclinic.controller;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
@Controller
public class AuditController {
    private final JdbcTemplate jdbc;
    public AuditController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @GetMapping("/admin/audit")
    public String list(Model model){
        model.addAttribute("events",jdbc.queryForList("select occurred_at,actor,action,target from clinic_audit order by id desc limit 200"));
        return "audit";
    }
}
