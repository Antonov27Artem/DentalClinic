package ru.dentalclinic.controller;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.dentalclinic.entity.*;
import ru.dentalclinic.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;

@Controller
@RequestMapping("/medical-records")
public class MedicalRecordController {
    private final PatientRepository patients; private final AppointmentRepository appointments; private final DoctorRepository doctors;
    private final ClinicalRecordRepository records; private final PaymentRepository payments;
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;
    public MedicalRecordController(PatientRepository p,AppointmentRepository a,DoctorRepository d,ClinicalRecordRepository r,PaymentRepository pay){patients=p;appointments=a;doctors=d;records=r;payments=pay;}

    @GetMapping("/my") public String my(Authentication auth){Patient p=patients.findByUsername(auth.getName()).orElseThrow(()->new java.util.NoSuchElementException("Профиль пациента не привязан к аккаунту."));return "redirect:/medical-records/"+p.getId();}
    @GetMapping("/{patientId}") public String view(@PathVariable Long patientId,Authentication auth,Model model){
        Patient p=patients.findById(patientId).orElseThrow(()->new IllegalArgumentException("Пациент не найден."));authorize(p,auth);
        boolean doctor = has(auth,"ROLE_DOCTOR") && !has(auth,"ROLE_ADMIN");
        var patientAppointments = doctor
                ? appointments.findByPatientAndDoctor_UsernameOrderByAppointmentDateTimeDesc(p, auth.getName())
                : appointments.findByPatientOrderByAppointmentDateTimeDesc(p);
        var patientRecords = has(auth,"ROLE_REGISTRAR") && !has(auth,"ROLE_ADMIN") ? java.util.List.<ClinicalRecord>of() : doctor
                ? records.findDoctorRecords(p, auth.getName())
                : records.findByPatientOrderByCreatedAtDesc(p);
        var patientPayments = doctor
                ? payments.findDoctorPayments(p, auth.getName())
                : payments.findByPatientOrderByPaidAtDesc(p);
        model.addAttribute("patient",p);model.addAttribute("appointments",patientAppointments);
        model.addAttribute("records",has(auth,"ROLE_REGISTRAR") && !has(auth,"ROLE_ADMIN") ? java.util.List.of() : patientRecords);model.addAttribute("payments",patientPayments);
        model.addAttribute("doctorView",doctor);
        model.addAttribute("recordForm",new RecordForm());model.addAttribute("paymentForm",new PaymentForm());return "medical-records/view";
    }
    @PostMapping("/{patientId}/entries") @org.springframework.transaction.annotation.Transactional public String addEntry(@PathVariable Long patientId,@ModelAttribute RecordForm form,Authentication auth,RedirectAttributes redirect){
        Patient p=patients.findById(patientId).orElseThrow();authorize(p,auth);if(!has(auth,"ROLE_ADMIN")&&!has(auth,"ROLE_DOCTOR"))throw new org.springframework.security.access.AccessDeniedException("Недостаточно прав");
        if (form.visitDate!=null && form.visitDate.isAfter(LocalDate.now()) || java.util.stream.Stream.of(form.diagnosis,form.treatment,form.prescription,form.examOrders,form.examResults,form.serviceDescription).allMatch(v->v==null || v.isBlank())) {redirect.addFlashAttribute("error","Укажите дату не в будущем и содержание медицинской записи.");return "redirect:/medical-records/"+patientId;}
        if (tooLong(form.serviceDescription,4000)||tooLong(form.diagnosis,2000)||tooLong(form.treatment,4000)||tooLong(form.prescription,4000)||tooLong(form.examOrders,2000)||tooLong(form.examResults,4000)) {redirect.addFlashAttribute("error","Текст медицинской записи превышает допустимую длину.");return "redirect:/medical-records/"+patientId;}
        ClinicalRecord r=new ClinicalRecord();r.setPatient(p);
        if(form.correctionOfId!=null) {
            var previous=records.findById(form.correctionOfId).orElseThrow();
            if(!previous.getPatient().getId().equals(patientId) || !auth.getName().equals(previous.getAuthor())) throw new org.springframework.security.access.AccessDeniedException("Исправление может добавить только автор записи.");
            r.setCorrectionOfId(previous.getId()); r.setAppointment(previous.getAppointment());
        }
        r.setVisitDate(form.visitDate != null ? form.visitDate : LocalDate.now());
        r.setExamOrders(form.examOrders);r.setExamResults(form.examResults);r.setServiceDescription(form.serviceDescription);r.setDiagnosis(form.diagnosis);r.setTreatment(form.treatment);r.setPrescription(form.prescription);r.setAuthor(auth.getName());r.setCreatedAt(LocalDateTime.now());records.save(r); jdbc.update("insert into clinic_audit(actor,action,target) values (?,?,?)",auth.getName(),"CLINICAL_ENTRY",r.getId().toString());
        redirect.addFlashAttribute("success","Запись медицинской карты добавлена.");return "redirect:/medical-records/"+patientId;
    }
    @PostMapping("/{patientId}/payments") @org.springframework.transaction.annotation.Transactional public String addPayment(@PathVariable Long patientId,@ModelAttribute PaymentForm form,Authentication auth,RedirectAttributes redirect){
        if(!has(auth,"ROLE_ADMIN")&&!has(auth,"ROLE_REGISTRAR"))throw new org.springframework.security.access.AccessDeniedException("Недостаточно прав");
        Patient p=patients.findById(patientId).orElseThrow();if(form.amount==null||form.amount.signum()<=0||form.amount.stripTrailingZeros().scale()>2||form.amount.compareTo(new BigDecimal("9999999999.99"))>0||form.method==null||!java.util.Set.of("Наличные","Карта","Перевод").contains(form.method)||tooLong(form.comment,500)){redirect.addFlashAttribute("error","Укажите допустимую сумму с точностью до копеек, способ оплаты и комментарий до 500 символов.");return "redirect:/medical-records/"+patientId;}
        Payment payment=new Payment();payment.setPatient(p);payment.setAmount(form.amount);payment.setMethod(form.method);payment.setComment(form.comment);payment.setReceivedBy(auth.getName());payment.setPaidAt(LocalDateTime.now());
        if(form.appointmentId!=null){Appointment a=appointments.findById(form.appointmentId).orElseThrow();if(!a.getPatient().getId().equals(patientId))throw new IllegalArgumentException("Приём не относится к пациенту.");payment.setAppointment(a);}payments.save(payment); jdbc.update("insert into clinic_audit(actor,action,target) values (?,?,?)",auth.getName(),"PAYMENT_CREATE",payment.getId().toString());
        redirect.addFlashAttribute("success","Платёж добавлен в медицинскую карту.");return "redirect:/medical-records/"+patientId;
    }
    private void authorize(Patient p,Authentication auth){
        if(has(auth,"ROLE_ADMIN")||has(auth,"ROLE_REGISTRAR"))return;
        if(has(auth,"ROLE_PATIENT")){if(p.getUsername()!=null&&p.getUsername().equals(auth.getName()))return;throw new org.springframework.security.access.AccessDeniedException("Это не ваша медицинская карта.");}
        if(has(auth,"ROLE_DOCTOR")&&appointments.existsByPatient_IdAndDoctor_UsernameAndStatusNot(p.getId(),auth.getName(),"Отменён"))return;
        throw new org.springframework.security.access.AccessDeniedException("Нет доступа к медицинской карте.");
    }
    private boolean tooLong(String value,int limit){return value!=null && value.length()>limit;}
    private boolean has(Authentication a,String role){return a.getAuthorities().stream().anyMatch(x->role.equals(x.getAuthority()));}
    public static class RecordForm {private Long correctionOfId; public Long getCorrectionOfId(){return correctionOfId;} public void setCorrectionOfId(Long v){correctionOfId=v;} private LocalDate visitDate;private String serviceDescription,diagnosis,treatment,prescription,examOrders,examResults;public String getExamOrders(){return examOrders;}public void setExamOrders(String v){examOrders=v;}public String getExamResults(){return examResults;}public void setExamResults(String v){examResults=v;}public LocalDate getVisitDate(){return visitDate;}public void setVisitDate(LocalDate v){visitDate=v;}public String getServiceDescription(){return serviceDescription;}public void setServiceDescription(String v){serviceDescription=v;}public String getDiagnosis(){return diagnosis;}public void setDiagnosis(String v){diagnosis=v;}public String getTreatment(){return treatment;}public void setTreatment(String v){treatment=v;}public String getPrescription(){return prescription;}public void setPrescription(String v){prescription=v;}}
    public static class PaymentForm {private Long appointmentId;private BigDecimal amount;private String method,comment;public Long getAppointmentId(){return appointmentId;}public void setAppointmentId(Long v){appointmentId=v;}public BigDecimal getAmount(){return amount;}public void setAmount(BigDecimal v){amount=v;}public String getMethod(){return method;}public void setMethod(String v){method=v;}public String getComment(){return comment;}public void setComment(String v){comment=v;}}
}
