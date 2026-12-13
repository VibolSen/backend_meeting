package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.service.SecurityPrivacyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SecurityPrivacyController {

    private final SecurityPrivacyService securityPrivacyService;

    // ---- 2FA ----
    @PostMapping("/security/2fa/setup")
    public ResponseEntity<Map<String, Object>> setup2Fa() {
        return ResponseEntity.ok(securityPrivacyService.setupTwoFactor());
    }

    @PostMapping("/security/2fa/verify")
    public ResponseEntity<Map<String, Object>> verify2Fa(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(securityPrivacyService.verifyAndEnableTwoFactor(body != null ? body.get("code") : null));
    }

    @PostMapping("/security/2fa/disable")
    public ResponseEntity<Map<String, Object>> disable2Fa() {
        return ResponseEntity.ok(securityPrivacyService.disableTwoFactor());
    }

    // ---- SSO ----
    @GetMapping("/security/sso-config")
    public ResponseEntity<Map<String, Object>> getSsoConfig() {
        return ResponseEntity.ok(securityPrivacyService.getSsoConfig());
    }

    @PutMapping("/security/sso-config")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> updateSsoConfig(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(securityPrivacyService.updateSsoConfig(body));
    }

    // ---- DELEGATES ----
    @GetMapping("/security/delegates")
    public ResponseEntity<List<Map<String, Object>>> getDelegates() {
        return ResponseEntity.ok(securityPrivacyService.getMyDelegates());
    }

    @PostMapping("/security/delegates")
    public ResponseEntity<Map<String, Object>> addDelegate(@RequestBody Map<String, Object> body) {
        Long delegateUserId = Long.valueOf(String.valueOf(body.get("delegateUserId")));
        boolean canBook = body.get("canBookOnBehalf") == null || Boolean.parseBoolean(String.valueOf(body.get("canBookOnBehalf")));
        boolean canApprove = body.get("canApprove") != null && Boolean.parseBoolean(String.valueOf(body.get("canApprove")));
        return ResponseEntity.ok(securityPrivacyService.addDelegate(delegateUserId, canBook, canApprove));
    }

    @DeleteMapping("/security/delegates/{id}")
    public ResponseEntity<Void> removeDelegate(@PathVariable Long id) {
        securityPrivacyService.removeDelegate(id);
        return ResponseEntity.noContent().build();
    }

    // ---- PRIVACY & GDPR ----
    @GetMapping("/privacy/gdpr-export")
    public ResponseEntity<Map<String, Object>> exportGdpr() {
        return ResponseEntity.ok(securityPrivacyService.exportMyGdprData());
    }

    @PostMapping("/privacy/retention-purge")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> purgeRetention(@RequestParam(required = false) Integer days) {
        return ResponseEntity.ok(securityPrivacyService.runRetentionPurge(days));
    }

    @DeleteMapping("/privacy/me/anonymize")
    public ResponseEntity<Map<String, Object>> anonymizeMe() {
        return ResponseEntity.ok(securityPrivacyService.anonymizeCurrentUser());
    }
}
