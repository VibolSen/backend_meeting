package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.PolicyRule;
import Vibol.SEN.meetingManagements.repository.PolicyRuleRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/governance/policy-rules")
@RequiredArgsConstructor
public class GovernanceController {

    private final PolicyRuleRepository policyRuleRepository;

    @GetMapping
    public ResponseEntity<List<PolicyRule>> getRules() {
        return ResponseEntity.ok(policyRuleRepository.findAllByOrderByRuleIdAsc());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PolicyRule> createRule(@Valid @RequestBody PolicyRule rule) {
        rule.setRuleId(null);
        return new ResponseEntity<>(policyRuleRepository.save(rule), HttpStatus.CREATED);
    }

    @PatchMapping("/{id}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PolicyRule> toggleRule(@PathVariable Long id) {
        PolicyRule rule = policyRuleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Policy rule not found with ID: " + id));
        rule.setIsEnabled(!Boolean.TRUE.equals(rule.getIsEnabled()));
        return ResponseEntity.ok(policyRuleRepository.save(rule));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteRule(@PathVariable Long id) {
        if (!policyRuleRepository.existsById(id)) {
            throw new ResourceNotFoundException("Policy rule not found with ID: " + id);
        }
        policyRuleRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
