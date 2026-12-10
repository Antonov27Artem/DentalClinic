package ru.dentalclinic.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;
import java.time.LocalDate;

public class UserForm {
    @NotBlank @Size(min=4,max=100) @jakarta.validation.constraints.Pattern(regexp="^[a-zA-Z0-9._-]+$") private String username;
    @Size(max=100) private String displayName;
    @Size(max=72) private String password;
    @NotBlank private String role = "ROLE_PATIENT";
    private boolean enabled = true;
    @jakarta.validation.constraints.Past private LocalDate birthDate;
    @Size(max=30) private String phone;
    @Email @Size(max=120) private String email;
    @Size(max=100) private String specialization;
    public String getUsername(){return username;} public void setUsername(String v){username=v;}
    public String getDisplayName(){return displayName;} public void setDisplayName(String v){displayName=v;}
    public String getPassword(){return password;} public void setPassword(String v){password=v;}
    public String getRole(){return role;} public void setRole(String v){role=v;}
    public boolean isEnabled(){return enabled;} public void setEnabled(boolean v){enabled=v;}
    public LocalDate getBirthDate(){return birthDate;} public void setBirthDate(LocalDate v){birthDate=v;}
    public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
    public String getEmail(){return email;} public void setEmail(String v){email=v;}
    public String getSpecialization(){return specialization;} public void setSpecialization(String v){specialization=v;}
    @jakarta.validation.constraints.DecimalMin("0.00") @jakarta.validation.constraints.Digits(integer=8,fraction=2)
    private java.math.BigDecimal visitPrice;
    public java.math.BigDecimal getVisitPrice(){return visitPrice;}
    public void setVisitPrice(java.math.BigDecimal value){visitPrice=value;}
}
