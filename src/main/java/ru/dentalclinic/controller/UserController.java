package ru.dentalclinic.controller;

import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.dentalclinic.service.DoctorPhotoStorageService;
import java.io.IOException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/users")
public class UserController {
    private static final Set<String> ROLES=Set.of("ROLE_ADMIN","ROLE_REGISTRAR","ROLE_DOCTOR","ROLE_PATIENT");
    private final JdbcTemplate jdbc; private final JdbcUserDetailsManager users; private final PasswordEncoder encoder; private final DoctorPhotoStorageService photos;
    public UserController(JdbcTemplate jdbc, JdbcUserDetailsManager users, PasswordEncoder encoder, DoctorPhotoStorageService photos){this.jdbc=jdbc;this.users=users;this.encoder=encoder;this.photos=photos;}

    @GetMapping public String list(Model model){
        var rows=jdbc.query("SELECT u.username,u.display_name,u.enabled,a.authority FROM users u LEFT JOIN authorities a ON a.username=u.username ORDER BY u.username,a.authority",
                (rs,row)->new UserRow(rs.getString("username"),rs.getString("display_name"),rs.getBoolean("enabled"),rs.getString("authority")));
        var grouped=rows.stream().collect(Collectors.groupingBy(UserRow::username,LinkedHashMap::new,Collectors.toList()));
        List<UserView> result=grouped.entrySet().stream().map(e->new UserView(e.getKey(),e.getValue().get(0).displayName(),
                e.getValue().stream().map(UserRow::authority).filter(Objects::nonNull).distinct().toList(),e.getValue().get(0).enabled())).toList();
        model.addAttribute("users",result);model.addAttribute("userCount",result.size());return "users/list";
    }
    @GetMapping("/new") public String createForm(Model model){model.addAttribute("form",new UserForm());model.addAttribute("creating",true);return "users/form";}
    @Transactional
    @PostMapping public String create(@Valid @ModelAttribute("form") UserForm form, BindingResult errors, @RequestParam(name="doctorPhoto", required=false) MultipartFile doctorPhoto, Model model, RedirectAttributes redirect){
        if (form.getUsername()!=null) form.setUsername(form.getUsername().trim().toLowerCase(java.util.Locale.ROOT));
        validate(form,errors,true);
        if(errors.hasErrors()){model.addAttribute("creating",true);return "users/form";}
        var detail=org.springframework.security.core.userdetails.User.withUsername(form.getUsername().trim()).password(encoder.encode(form.getPassword())).authorities(form.getRole()).disabled(!form.isEnabled()).build();
        users.createUser(detail);jdbc.update("UPDATE users SET display_name=? WHERE username=?",blankToNull(form.getDisplayName()),form.getUsername().trim());
        if("ROLE_PATIENT".equals(form.getRole())) jdbc.update("INSERT INTO patients(full_name,birth_date,phone,email,username) VALUES (?,?,?,?,?)",form.getDisplayName().trim(),form.getBirthDate(),blankToNull(form.getPhone()),blankToNull(form.getEmail()),form.getUsername().trim());
        if("ROLE_DOCTOR".equals(form.getRole())) {
            String photoPath = null;
            try {
                if (doctorPhoto != null && !doctorPhoto.isEmpty()) photoPath = photos.store(doctorPhoto);
                jdbc.update("INSERT INTO doctors(full_name,specialization,username,photo_url,visit_price) VALUES (?,?,?,?,?)",form.getDisplayName().trim(),form.getSpecialization().trim(),form.getUsername().trim(),photoPath,form.getVisitPrice());
            } catch (IOException | IllegalArgumentException ex) {
                if (photoPath != null) photos.delete(photoPath);
                users.deleteUser(form.getUsername().trim());
                model.addAttribute("creating",true); model.addAttribute("uploadError",ex.getMessage()); return "users/form";
            }
        }
        redirect.addFlashAttribute("success","Аккаунт создан.");return "redirect:/users";
    }
    @GetMapping("/{username}/edit") public String editForm(@PathVariable String username,Model model){
        if (!users.userExists(username)) throw new java.util.NoSuchElementException("Аккаунт не найден.");
        UserForm f=load(username);model.addAttribute("form",f);model.addAttribute("creating",false);model.addAttribute("originalUsername",username);return "users/form";
    }
    @Transactional
    @PostMapping("/{username}") public String update(@PathVariable String username,@Valid @ModelAttribute("form") UserForm form,BindingResult errors,@RequestParam(name="doctorPhoto", required=false) MultipartFile doctorPhoto,Model model,RedirectAttributes redirect, Authentication auth){
        if (!users.userExists(username)) throw new java.util.NoSuchElementException("Аккаунт не найден.");
        if(!username.equals(form.getUsername())) errors.rejectValue("username","immutable","Логин нельзя изменить.");
        validate(form,errors,false);
        if (username.equals(auth.getName()) && (!"ROLE_ADMIN".equals(form.getRole()) || !form.isEnabled())) errors.rejectValue("role","self","Нельзя лишить себя прав администратора или заблокировать свой аккаунт.");
        boolean needsPatient="ROLE_PATIENT".equals(form.getRole()) && jdbc.queryForObject("SELECT count(*) FROM patients WHERE username=?",Long.class,username)==0;
        boolean needsDoctor="ROLE_DOCTOR".equals(form.getRole()) && jdbc.queryForObject("SELECT count(*) FROM doctors WHERE username=?",Long.class,username)==0;
        if (needsPatient || needsDoctor) {
            if(form.getDisplayName()==null || form.getDisplayName().isBlank()) errors.rejectValue("displayName","required","Укажите ФИО.");
            if(needsPatient && form.getBirthDate()==null) errors.rejectValue("birthDate","required","Укажите дату рождения.");
            if(needsDoctor && form.getVisitPrice()==null) errors.rejectValue("visitPrice","required","Укажите стоимость приёма.");
            if(needsDoctor && (form.getSpecialization()==null || form.getSpecialization().isBlank())) errors.rejectValue("specialization","required","Укажите специализацию.");
        }
        if(errors.hasErrors()){model.addAttribute("creating",false);model.addAttribute("originalUsername",username);return "users/form";}
        if (needsPatient) jdbc.update("INSERT INTO patients(full_name,birth_date,phone,email,username) VALUES (?,?,?,?,?)",form.getDisplayName().trim(),form.getBirthDate(),blankToNull(form.getPhone()),blankToNull(form.getEmail()),username);
        if (needsDoctor) jdbc.update("INSERT INTO doctors(full_name,specialization,username,visit_price) VALUES (?,?,?,?)",form.getDisplayName().trim(),form.getSpecialization().trim(),username,form.getVisitPrice());
        String password=form.getPassword();
        String encoded= password==null||password.isBlank()?jdbc.queryForObject("SELECT password FROM users WHERE username=?",String.class,username):encoder.encode(password);
        jdbc.update("UPDATE users SET display_name=?,enabled=?,password=? WHERE username=?",blankToNull(form.getDisplayName()),form.isEnabled(),encoded,username);
        if(form.getDisplayName()!=null&&!form.getDisplayName().isBlank()){
            jdbc.update("UPDATE patients SET full_name=? WHERE username=?",form.getDisplayName().trim(),username);
            jdbc.update("UPDATE doctors SET full_name=? WHERE username=?",form.getDisplayName().trim(),username);
        }
        jdbc.update("DELETE FROM authorities WHERE username=?",username);jdbc.update("INSERT INTO authorities(username,authority) VALUES (?,?)",username,form.getRole());
        if ("ROLE_DOCTOR".equals(form.getRole()) && doctorPhoto != null && !doctorPhoto.isEmpty()) {
            String stored = null;
            try { stored = photos.store(doctorPhoto); jdbc.update("UPDATE doctors SET photo_url=? WHERE username=?",stored,username); }
            catch (IOException | IllegalArgumentException ex) { if (stored != null) photos.delete(stored); model.addAttribute("creating",false);model.addAttribute("originalUsername",username);org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();model.addAttribute("uploadError",ex.getMessage());return "users/form"; }
        }
        jdbc.update("insert into clinic_audit(actor,action,target) values (?,?,?)",auth.getName(),"ACCOUNT_UPDATE",username);
        redirect.addFlashAttribute("success","Аккаунт обновлён.");return "redirect:/users";
    }
    @Transactional
    @PostMapping("/{username}/delete") public String delete(@PathVariable String username,Authentication auth,RedirectAttributes redirect){
        if(username.equals(auth.getName())){redirect.addFlashAttribute("error","Нельзя удалить собственную учётную запись.");return "redirect:/users";}
        if(!users.userExists(username)){redirect.addFlashAttribute("error","Аккаунт не найден.");return "redirect:/users";}
        jdbc.update("UPDATE patients SET username=NULL WHERE username=?",username);jdbc.update("UPDATE doctors SET username=NULL WHERE username=?",username);
        jdbc.update("insert into retired_usernames(username) values (?)",username);
        jdbc.update("insert into clinic_audit(actor,action,target) values (?,?,?)",auth.getName(),"ACCOUNT_DELETE",username);
        jdbc.update("delete from notification_reads where username=?",username);
        users.deleteUser(username);redirect.addFlashAttribute("success","Аккаунт удалён. Профиль пациента/врача сохранён без привязки к логину.");return "redirect:/users";
    }
    private UserForm load(String username){
        return jdbc.queryForObject("SELECT u.username,u.display_name,u.enabled,a.authority FROM users u LEFT JOIN authorities a ON a.username=u.username WHERE u.username=? LIMIT 1",
                (rs,n)->{UserForm f=new UserForm();f.setUsername(rs.getString("username"));f.setDisplayName(rs.getString("display_name"));f.setEnabled(rs.getBoolean("enabled"));String r=rs.getString("authority");f.setRole(r==null?"ROLE_PATIENT":r);return f;},username);
    }
    private void validate(UserForm f,BindingResult e,boolean create){
        if(f.getRole()==null || !ROLES.contains(f.getRole()))e.rejectValue("role","invalid","Выберите допустимую роль.");
        if(f.getPassword()!=null && f.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) e.rejectValue("password","length","Пароль не должен превышать 72 байта UTF-8.");
        if(create&&(f.getPassword()==null||f.getPassword().length()<8))e.rejectValue("password","weak","Пароль должен содержать не менее 8 символов.");
        if(!create&&f.getPassword()!=null&&!f.getPassword().isBlank()&&f.getPassword().length()<8)e.rejectValue("password","weak","Пароль должен содержать не менее 8 символов.");
        if(create&&f.getUsername()!=null&&!f.getUsername().isBlank()&&(jdbc.queryForObject("select count(*) from users where lower(username)=lower(?)",Long.class,f.getUsername())>0 || jdbc.queryForObject("select count(*) from retired_usernames where lower(username)=lower(?)",Long.class,f.getUsername())>0))e.rejectValue("username","exists","Такой логин уже существует.");
        if(create&&"ROLE_PATIENT".equals(f.getRole())){if(f.getDisplayName()==null||f.getDisplayName().isBlank())e.rejectValue("displayName","required","Для пациента укажите ФИО.");if(f.getBirthDate()==null)e.rejectValue("birthDate","required","Укажите дату рождения пациента.");}
        if(create&&"ROLE_DOCTOR".equals(f.getRole())){if(f.getVisitPrice()==null)e.rejectValue("visitPrice","required","Укажите стоимость приёма.");if(f.getDisplayName()==null||f.getDisplayName().isBlank())e.rejectValue("displayName","required","Для врача укажите ФИО.");if(f.getSpecialization()==null||f.getSpecialization().isBlank())e.rejectValue("specialization","required","Укажите специализацию врача.");}
    }
    private String blankToNull(String s){return s==null||s.isBlank()?null:s.trim();}
    private record UserRow(String username,String displayName,boolean enabled,String authority){}
    public record UserView(String username,String displayName,List<String> authorities,boolean enabled){
        public String getRoleLabels(){if(authorities==null||authorities.isEmpty())return "Роль не назначена";return authorities.stream().map(r->switch(r){case "ROLE_ADMIN"->"Администратор";case "ROLE_PATIENT"->"Пациент";case "ROLE_DOCTOR"->"Врач";case "ROLE_REGISTRAR"->"Регистратура";default->r;}).collect(Collectors.joining(", "));}
    }
}
