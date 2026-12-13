package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.OperationsDTOs.*;
import Vibol.SEN.meetingManagements.service.OperationsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/operations")
@RequiredArgsConstructor
public class OperationsController {

    private final OperationsService operationsService;

    // ---- VENDORS ----
    @GetMapping("/vendors")
    public ResponseEntity<List<VendorDTO>> getVendors() {
        return ResponseEntity.ok(operationsService.getAllVendors());
    }

    @PostMapping("/vendors")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VendorDTO> createVendor(@Valid @RequestBody VendorDTO request) {
        return new ResponseEntity<>(operationsService.createVendor(request), HttpStatus.CREATED);
    }

    @PutMapping("/vendors/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VendorDTO> updateVendor(@PathVariable Long id, @Valid @RequestBody VendorDTO request) {
        return ResponseEntity.ok(operationsService.updateVendor(id, request));
    }

    @DeleteMapping("/vendors/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteVendor(@PathVariable Long id) {
        operationsService.deleteVendor(id);
        return ResponseEntity.noContent().build();
    }

    // ---- EQUIPMENT CHECK-OUT / RETURN ----
    @GetMapping("/checkouts")
    public ResponseEntity<List<EquipmentCheckoutDTO>> getCheckouts() {
        return ResponseEntity.ok(operationsService.getAllCheckouts());
    }

    @PostMapping("/checkouts")
    public ResponseEntity<EquipmentCheckoutDTO> createCheckout(@Valid @RequestBody CheckoutCreateRequest request) {
        return new ResponseEntity<>(operationsService.createCheckout(request), HttpStatus.CREATED);
    }

    @PatchMapping("/checkouts/{id}/return")
    public ResponseEntity<EquipmentCheckoutDTO> returnCheckout(
            @PathVariable Long id,
            @RequestBody(required = false) CheckoutReturnRequest request) {
        return ResponseEntity.ok(operationsService.returnCheckout(id, request));
    }

    // ---- CATERING & DIETARY ----
    @GetMapping("/catering")
    public ResponseEntity<List<CateringOrderDTO>> getAllCatering() {
        return ResponseEntity.ok(operationsService.getAllCateringOrders());
    }

    @GetMapping("/catering/meeting/{meetingId}")
    public ResponseEntity<List<CateringOrderDTO>> getMeetingCatering(@PathVariable Long meetingId) {
        return ResponseEntity.ok(operationsService.getCateringByMeeting(meetingId));
    }

    @PostMapping("/catering")
    public ResponseEntity<CateringOrderDTO> createCatering(@Valid @RequestBody CateringCreateRequest request) {
        return new ResponseEntity<>(operationsService.createCateringOrder(request), HttpStatus.CREATED);
    }

    @PatchMapping("/catering/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT_STAFF')")
    public ResponseEntity<CateringOrderDTO> updateCateringStatus(@PathVariable Long id, @RequestParam String status) {
        return ResponseEntity.ok(operationsService.updateCateringStatus(id, status));
    }

    // ---- HOUSEKEEPING QUEUE ----
    @GetMapping("/housekeeping")
    public ResponseEntity<List<HousekeepingTaskDTO>> getHousekeeping() {
        return ResponseEntity.ok(operationsService.getAllHousekeepingTasks());
    }

    @PostMapping("/housekeeping")
    public ResponseEntity<HousekeepingTaskDTO> createHousekeeping(@Valid @RequestBody HousekeepingCreateRequest request) {
        return new ResponseEntity<>(operationsService.createHousekeepingTask(request), HttpStatus.CREATED);
    }

    @PatchMapping("/housekeeping/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT_STAFF', 'ORGANIZER')")
    public ResponseEntity<HousekeepingTaskDTO> updateHousekeepingStatus(@PathVariable Long id, @RequestParam String status) {
        return ResponseEntity.ok(operationsService.updateHousekeepingStatus(id, status));
    }
}
