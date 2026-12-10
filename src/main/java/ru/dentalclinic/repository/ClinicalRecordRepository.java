package ru.dentalclinic.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.dentalclinic.entity.ClinicalRecord;
import ru.dentalclinic.entity.Patient;
import java.util.List;

public interface ClinicalRecordRepository extends JpaRepository<ClinicalRecord,Long> {
    List<ClinicalRecord> findByPatientOrderByCreatedAtDesc(Patient patient);

    @Query("select r from ClinicalRecord r left join r.appointment a left join a.doctor d where r.patient = :patient and " +
            "(r.author = :username or d.username = :username) " +
            "order by r.createdAt desc")
    List<ClinicalRecord> findDoctorRecords(@Param("patient") Patient patient, @Param("username") String username);
}
