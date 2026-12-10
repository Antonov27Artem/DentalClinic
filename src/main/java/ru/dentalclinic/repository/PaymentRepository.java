package ru.dentalclinic.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.dentalclinic.entity.Payment;
import ru.dentalclinic.entity.Patient;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment,Long> {
    List<Payment> findByPatientOrderByPaidAtDesc(Patient patient);

    @Query("select p from Payment p where p.patient = :patient and p.appointment is not null " +
            "and p.appointment.doctor.username = :username order by p.paidAt desc")
    List<Payment> findDoctorPayments(@Param("patient") Patient patient, @Param("username") String username);
}
