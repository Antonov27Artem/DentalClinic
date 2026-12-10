package ru.dentalclinic.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.dentalclinic.entity.Patient;
import java.util.List;
import java.util.Optional;
public interface PatientRepository extends JpaRepository<Patient, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from Patient p where p.id = :id")
    java.util.Optional<Patient> lockById(@org.springframework.data.repository.query.Param("id") Long id);

    List<Patient> findByFullNameContainingIgnoreCase(String query);
    Optional<Patient> findByUsername(String username);
    boolean existsByUsername(String username);

    @Query("select distinct a.patient from Appointment a where a.doctor.id = :doctorId and a.status <> 'Отменён' order by a.patient.fullName")
    List<Patient> findDistinctPatientsByDoctorId(@Param("doctorId") Long doctorId);

    @Query("select distinct a.patient from Appointment a where a.doctor.id = :doctorId and a.status <> 'Отменён' and lower(a.patient.fullName) like lower(concat('%', :query, '%')) order by a.patient.fullName")
    List<Patient> searchPatientsByDoctorId(@Param("doctorId") Long doctorId, @Param("query") String query);
}
