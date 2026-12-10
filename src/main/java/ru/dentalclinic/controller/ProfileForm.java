package ru.dentalclinic.controller;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
public class ProfileForm {
    @NotBlank @Size(max=100) private String fullName;
    @NotNull @Past @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) private LocalDate birthDate;
    @Size(max=30) private String phone;
    @Email @Size(max=120) private String email;
    @Size(max=300) private String address;
    public String getFullName() { return fullName; }
    public void setFullName(String value) { this.fullName=value; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate value) { this.birthDate=value; }
    public String getPhone() { return phone; }
    public void setPhone(String value) { this.phone=value; }
    public String getEmail() { return email; }
    public void setEmail(String value) { this.email=value; }
    public String getAddress() { return address; }
    public void setAddress(String value) { this.address=value; }
}
