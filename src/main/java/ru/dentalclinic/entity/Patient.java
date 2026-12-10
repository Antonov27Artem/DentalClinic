package ru.dentalclinic.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

@Entity
@Table(name = "patients")
public class Patient {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotBlank @Size(max = 100)
    @Column(nullable = false, length = 100)
    private String fullName;
    @NotNull @Past
    private LocalDate birthDate;
    @Size(max = 30)
    private String phone;
    @Email @Size(max = 120)
    private String email;
    @Size(max = 300)
    private String address;

    @Column(name = "username", unique = true, length = 100)
    private String username;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    @Size(max=50)
    @Column(name="policy_number",length=50)
    private String policyNumber;
    public String getPolicyNumber(){return policyNumber;}
    public void setPolicyNumber(String value){policyNumber = value == null || value.isEmpty() ? null : value;}
}
