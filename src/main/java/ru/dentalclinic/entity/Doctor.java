package ru.dentalclinic.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

@Entity
@Table(name = "doctors")
public class Doctor {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotBlank @Size(max = 100)
    @Column(nullable = false, length = 100)
    private String fullName;
    @NotBlank @Size(max = 100)
    @Column(nullable = false, length = 100)
    private String specialization;
    @Size(max = 30)
    private String phone;
    @Email @Size(max = 120)
    private String email;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(name = "username", unique = true, length = 100)
    private String username;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getSpecialization() { return specialization; }
    public void setSpecialization(String specialization) { this.specialization = specialization; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    @jakarta.validation.constraints.DecimalMin("0.00") @jakarta.validation.constraints.Digits(integer=8,fraction=2)
    @jakarta.persistence.Column(name="visit_price",precision=10,scale=2)
    private java.math.BigDecimal visitPrice;
    public java.math.BigDecimal getVisitPrice(){return visitPrice;}
    public void setVisitPrice(java.math.BigDecimal value){visitPrice=value;}
}
