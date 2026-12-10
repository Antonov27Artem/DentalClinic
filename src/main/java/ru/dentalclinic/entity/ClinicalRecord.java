package ru.dentalclinic.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.LocalDate;

@Entity
@Table(name="clinical_records")
public class ClinicalRecord {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional=false) @JoinColumn(name="patient_id", nullable=false) private Patient patient;
    @ManyToOne @JoinColumn(name="appointment_id") private Appointment appointment;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    @Column(name="visit_date") private LocalDate visitDate=LocalDate.now();
    @Column(name="service_name", length=150) private String serviceName;
    @Column(name="service_description", length=4000) private String serviceDescription;
    @Column(length=2000) private String diagnosis;
    @Column(length=4000) private String treatment;
    @Column(length=4000) private String prescription;
    @Column(length=100) private String author;
    @Column(name="correction_of_id") private Long correctionOfId;
    public Long getCorrectionOfId(){return correctionOfId;} public void setCorrectionOfId(Long v){correctionOfId=v;}
    @Column(name="exam_orders", length=2000) private String examOrders;
    @Column(name="exam_results", length=4000) private String examResults;
    public String getExamOrders(){return examOrders;} public void setExamOrders(String v){examOrders=v;}
    public String getExamResults(){return examResults;} public void setExamResults(String v){examResults=v;}
    public Long getId(){return id;} public Patient getPatient(){return patient;} public void setPatient(Patient v){patient=v;}
    public Appointment getAppointment(){return appointment;} public void setAppointment(Appointment v){appointment=v;}
    public LocalDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(LocalDateTime v){createdAt=v;}
    public LocalDate getVisitDate(){return visitDate;} public void setVisitDate(LocalDate v){visitDate=v;}
    public String getServiceName(){return serviceName;} public void setServiceName(String v){serviceName=v;}
    public String getServiceDescription(){return serviceDescription;} public void setServiceDescription(String v){serviceDescription=v;}
    public String getDiagnosis(){return diagnosis;} public void setDiagnosis(String v){diagnosis=v;}
    public String getTreatment(){return treatment;} public void setTreatment(String v){treatment=v;}
    public String getPrescription(){return prescription;} public void setPrescription(String v){prescription=v;}
    public String getAuthor(){return author;} public void setAuthor(String v){author=v;}
}
