package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.PolicyRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PolicyRuleRepository extends JpaRepository<PolicyRule, Long> {
    List<PolicyRule> findAllByOrderByRuleIdAsc();
}
