package ru.dentalclinic.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.dentalclinic.entity.ServiceItem;
public interface ServiceItemRepository extends JpaRepository<ServiceItem, Long> {
    boolean existsByNameIgnoreCase(String name);
}
