package ru.dentalclinic.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name="payments")
public class Payment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional=false) @JoinColumn(name="patient_id", nullable=false) private Patient patient;
    @ManyToOne @JoinColumn(name="appointment_id") private Appointment appointment;
    @Column(nullable=false, precision=12, scale=2) private BigDecimal amount;
    @Column(nullable=false, length=30) private String method;
    @Column(nullable=false) private LocalDateTime paidAt=LocalDateTime.now();
    @Column(length=500) private String comment;
    @Column(length=100) private String receivedBy;
    public Long getId(){return id;} public Patient getPatient(){return patient;} public void setPatient(Patient v){patient=v;}
    public Appointment getAppointment(){return appointment;} public void setAppointment(Appointment v){appointment=v;}
    public BigDecimal getAmount(){return amount;} public void setAmount(BigDecimal v){amount=v;}
    public String getMethod(){return method;} public void setMethod(String v){method=v;}
    public LocalDateTime getPaidAt(){return paidAt;} public void setPaidAt(LocalDateTime v){paidAt=v;}
    public String getComment(){return comment;} public void setComment(String v){comment=v;}
    public String getReceivedBy(){return receivedBy;} public void setReceivedBy(String v){receivedBy=v;}
}
