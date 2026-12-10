package ru.dentalclinic.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.dentalclinic.entity.Doctor;
import java.util.List;
public interface DoctorRepository extends JpaRepository<Doctor, Long> {
    List<Doctor> findByFullNameContainingIgnoreCaseOrSpecializationContainingIgnoreCase(String name, String specialization);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select d from Doctor d where d.id = :id")
    java.util.Optional<Doctor> lockById(@org.springframework.data.repository.query.Param("id") Long id);
    boolean existsBySpecializationIgnoreCase(String specialization);
    java.util.Optional<Doctor> findByUsername(String username);
}
