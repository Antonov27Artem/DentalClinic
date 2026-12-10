package ru.dentalclinic.controller;

import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.time.LocalTime;

public class ScheduleForm {
    private Long doctorId;
    @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date = LocalDate.now();
    @NotNull @DateTimeFormat(pattern = "HH:mm")
    private LocalTime startTime = LocalTime.of(10, 0);
    @NotNull @DateTimeFormat(pattern = "HH:mm")
    private LocalTime endTime = LocalTime.of(22, 0);
    @NotNull private Integer slotMinutes = 60;
    public Long getDoctorId(){return doctorId;} public void setDoctorId(Long v){doctorId=v;}
    public LocalDate getDate(){return date;} public void setDate(LocalDate v){date=v;}
    public LocalTime getStartTime(){return startTime;} public void setStartTime(LocalTime v){startTime=v;}
    public LocalTime getEndTime(){return endTime;} public void setEndTime(LocalTime v){endTime=v;}
    public Integer getSlotMinutes(){return slotMinutes;} public void setSlotMinutes(Integer v){slotMinutes=v;}
}
