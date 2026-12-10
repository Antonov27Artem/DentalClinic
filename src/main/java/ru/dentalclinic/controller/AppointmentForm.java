package ru.dentalclinic.controller;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
public class AppointmentForm {
    @NotNull private Long doctorId;
    private Long serviceId;
    @NotNull @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime appointmentDateTime;
    @Size(max=1000) private String notes;
    public Long getDoctorId(){return doctorId;} public void setDoctorId(Long v){doctorId=v;}
    public Long getServiceId(){return serviceId;} public void setServiceId(Long v){serviceId=v;}
    public LocalDateTime getAppointmentDateTime(){return appointmentDateTime;} public void setAppointmentDateTime(LocalDateTime v){appointmentDateTime=v;}
    public String getNotes(){return notes;} public void setNotes(String v){notes=v;}
}
