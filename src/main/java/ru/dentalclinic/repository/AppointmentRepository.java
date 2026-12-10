package ru.dentalclinic.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.dentalclinic.entity.Appointment;
import ru.dentalclinic.entity.Patient;

import java.time.LocalDateTime;
import java.util.List;

/** Запросы к записям пациентов на приём. */
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    List<Appointment> findByPatientOrderByAppointmentDateTimeDesc(Patient patient);

    List<Appointment> findByPatientAndDoctor_UsernameOrderByAppointmentDateTimeDesc(Patient patient, String username);

    boolean existsByDoctor_IdAndAppointmentDateTimeAndStatusNot(
            Long doctorId, LocalDateTime appointmentDateTime, String excludedStatus);

    List<Appointment> findByStatusNotOrderByAppointmentDateTimeAsc(String status);
    List<Appointment> findByDoctor_UsernameAndStatusNotOrderByAppointmentDateTimeAsc(String username, String status);
    boolean existsByPatient_IdAndAppointmentDateTimeAndStatusNot(Long patientId, LocalDateTime appointmentDateTime, String excludedStatus);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from Appointment a where a.id = :id")
    java.util.Optional<Appointment> lockById(@org.springframework.data.repository.query.Param("id") Long id);
    boolean existsByService_Id(Long serviceId);

    List<Appointment> findByDoctor_UsernameAndAppointmentDateTimeAfterAndStatusNotOrderByAppointmentDateTimeAsc(
            String username, LocalDateTime from, String excludedStatus);

    List<Appointment> findByAppointmentDateTimeAfterAndStatusNotOrderByAppointmentDateTimeAsc(
            LocalDateTime from, String excludedStatus);

    boolean existsByPatient_IdAndDoctor_UsernameAndStatusNot(Long patientId, String username, String status);
    boolean existsByDoctor_IdAndStatus(Long doctorId, String status);
    @org.springframework.data.jpa.repository.Query("select a.doctor.id from Appointment a where a.id = :id")
    java.util.Optional<Long> findDoctorId(@org.springframework.data.repository.query.Param("id") Long id);
    @org.springframework.data.jpa.repository.Query("select a.patient.id from Appointment a where a.id = :id")
    java.util.Optional<Long> findPatientId(@org.springframework.data.repository.query.Param("id") Long id);
    @org.springframework.data.jpa.repository.Query("select count(a) > 0 from Appointment a where a.patient.id = :patientId and a.status <> 'Отменён' and a.id <> :exceptId and a.appointmentDateTime > :lower and a.appointmentDateTime < :upper")
    boolean patientOverlaps(@org.springframework.data.repository.query.Param("patientId") Long patientId, @org.springframework.data.repository.query.Param("lower") LocalDateTime lower, @org.springframework.data.repository.query.Param("upper") LocalDateTime upper, @org.springframework.data.repository.query.Param("exceptId") Long exceptId);
    @org.springframework.data.jpa.repository.Query("select count(a) > 0 from Appointment a where a.doctor.id = :doctorId and a.status <> 'Отменён' and a.id <> :exceptId and a.appointmentDateTime > :lower and a.appointmentDateTime < :upper")
    boolean doctorOverlaps(@org.springframework.data.repository.query.Param("doctorId") Long doctorId, @org.springframework.data.repository.query.Param("lower") LocalDateTime lower, @org.springframework.data.repository.query.Param("upper") LocalDateTime upper, @org.springframework.data.repository.query.Param("exceptId") Long exceptId);
    default boolean patientBusy(Long patientId, LocalDateTime start, Long exceptId) {
        return patientOverlaps(patientId, start.minusHours(1), start.plusHours(1), exceptId);
    }
    default boolean doctorBusy(Long doctorId, LocalDateTime start, Long exceptId) {
        return doctorOverlaps(doctorId, start.minusHours(1), start.plusHours(1), exceptId);
    }

}
