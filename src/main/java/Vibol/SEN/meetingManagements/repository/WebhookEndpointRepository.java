package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.WebhookEndpoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WebhookEndpointRepository extends JpaRepository<WebhookEndpoint, Long> {
    List<WebhookEndpoint> findAllByOrderByCreatedAtDesc();
}
