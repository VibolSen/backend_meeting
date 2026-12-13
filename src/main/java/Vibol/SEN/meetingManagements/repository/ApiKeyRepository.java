package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.ApiKeyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKeyRecord, Long> {
    List<ApiKeyRecord> findAllByOrderByCreatedAtDesc();
    Optional<ApiKeyRecord> findByKeyHashAndActiveTrue(String keyHash);
}
