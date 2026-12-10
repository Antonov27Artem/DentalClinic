package ru.dentalclinic.controller;

import jakarta.validation.constraints.*;

public class DoctorAccountForm {
    @NotBlank @Size(max=100) private String fullName;
    @NotBlank @Size(max=100) private String specialization;
    @Size(max=30) private String phone;
    @Email @Size(max=120) private String email;
    @NotBlank @Size(min=4,max=100) @Pattern(regexp="^[a-zA-Z0-9._-]+$", message="Используйте латинские буквы, цифры, точку, дефис или подчёркивание") private String username;
    @NotBlank @Size(min=8,max=72) private String password;
    @NotBlank private String confirmPassword;
    public String getFullName(){return fullName;} public void setFullName(String v){fullName=v;}
    public String getSpecialization(){return specialization;} public void setSpecialization(String v){specialization=v;}
    public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
    public String getEmail(){return email;} public void setEmail(String v){email=v;}
    public String getUsername(){return username;} public void setUsername(String v){username=v;}
    public String getPassword(){return password;} public void setPassword(String v){password=v;}
    public String getConfirmPassword(){return confirmPassword;} public void setConfirmPassword(String v){confirmPassword=v;}
    @jakarta.validation.constraints.DecimalMin("0.00") @jakarta.validation.constraints.Digits(integer=8,fraction=2)
    @jakarta.validation.constraints.NotNull
    private java.math.BigDecimal visitPrice;
    public java.math.BigDecimal getVisitPrice(){return visitPrice;}
    public void setVisitPrice(java.math.BigDecimal value){visitPrice=value;}
}
