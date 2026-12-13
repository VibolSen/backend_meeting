package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.OperationsDTOs.*;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ConflictException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class OperationsService {

    private final VendorRepository vendorRepository;
    private final EquipmentCheckoutRepository checkoutRepository;
    private final CateringOrderRepository cateringRepository;
    private final HousekeepingTaskRepository housekeepingRepository;
    private final MaterialRepository materialRepository;
    private final MeetingRepository meetingRepository;
    private final RoomRepository roomRepository;
    private final StaffRepository staffRepository;
    private final UserRepository userRepository;

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication required");
        }
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // ---- VENDORS ----
    @Transactional(readOnly = true)
    public List<VendorDTO> getAllVendors() {
        return vendorRepository.findAllByOrderByNameAsc().stream()
                .map(this::mapVendor)
                .collect(Collectors.toList());
    }

    public VendorDTO createVendor(VendorDTO req) {
        Vendor v = Vendor.builder()
                .name(req.getName().trim())
                .category(req.getCategory().trim().toUpperCase())
                .contactName(req.getContactName())
                .phone(req.getPhone())
                .email(req.getEmail())
                .slaNotes(req.getSlaNotes())
                .status(req.getStatus() != null && !req.getStatus().isBlank() ? req.getStatus().toUpperCase() : "ACTIVE")
                .build();
        return mapVendor(vendorRepository.save(v));
    }

    public VendorDTO updateVendor(Long id, VendorDTO req) {
        Vendor v = vendorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vendor not found with ID: " + id));
        v.setName(req.getName().trim());
        v.setCategory(req.getCategory().trim().toUpperCase());
        v.setContactName(req.getContactName());
        v.setPhone(req.getPhone());
        v.setEmail(req.getEmail());
        v.setSlaNotes(req.getSlaNotes());
        if (req.getStatus() != null && !req.getStatus().isBlank()) {
            v.setStatus(req.getStatus().toUpperCase());
        }
        return mapVendor(vendorRepository.save(v));
    }

    public void deleteVendor(Long id) {
        if (!vendorRepository.existsById(id)) {
            throw new ResourceNotFoundException("Vendor not found with ID: " + id);
        }
        if (cateringRepository.existsByVendor_VendorId(id)) {
            throw new ConflictException("Cannot delete vendor because existing catering orders reference it. Mark the vendor as INACTIVE instead.");
        }
        vendorRepository.deleteById(id);
    }

    // ---- EQUIPMENT CHECK-OUT & RETURN ----
    @Transactional(readOnly = true)
    public List<EquipmentCheckoutDTO> getAllCheckouts() {
        LocalDateTime now = LocalDateTime.now();
        return checkoutRepository.findAllByOrderByCheckedOutAtDesc().stream()
                .map(c -> {
                    EquipmentCheckoutDTO dto = mapCheckout(c);
                    if ("CHECKED_OUT".equals(dto.getStatus()) && dto.getDueReturnAt() != null && dto.getDueReturnAt().isBefore(now)) {
                        dto.setStatus("OVERDUE");
                    }
                    return dto;
                })
                .collect(Collectors.toList());
    }

    public EquipmentCheckoutDTO createCheckout(CheckoutCreateRequest req) {
        User actor = getCurrentUser();
        Material material = materialRepository.findById(req.getMaterialId())
                .orElseThrow(() -> new ResourceNotFoundException("Material not found with ID: " + req.getMaterialId()));
        int qty = req.getQuantity() != null && req.getQuantity() > 0 ? req.getQuantity() : 1;
        if (material.getQuantityAvailable() < qty) {
            throw new BadRequestException("Insufficient stock for '" + material.getName() + "'. Available: " + material.getQuantityAvailable());
        }
        Meeting meeting = req.getMeetingId() != null
                ? meetingRepository.findById(req.getMeetingId()).orElse(null)
                : null;

        material.setQuantityAvailable(material.getQuantityAvailable() - qty);
        materialRepository.save(material);

        EquipmentCheckout checkout = EquipmentCheckout.builder()
                .material(material)
                .meeting(meeting)
                .checkedOutBy(actor)
                .quantity(qty)
                .status("CHECKED_OUT")
                .dueReturnAt(req.getDueReturnAt())
                .notes(req.getNotes())
                .build();
        return mapCheckout(checkoutRepository.save(checkout));
    }

    public EquipmentCheckoutDTO returnCheckout(Long checkoutId, CheckoutReturnRequest req) {
        EquipmentCheckout checkout = checkoutRepository.findById(checkoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Checkout record not found with ID: " + checkoutId));
        if ("RETURNED".equals(checkout.getStatus())) {
            throw new BadRequestException("This equipment checkout has already been returned.");
        }

        Material material = checkout.getMaterial();
        material.setQuantityAvailable(material.getQuantityAvailable() + checkout.getQuantity());
        materialRepository.save(material);

        checkout.setStatus("RETURNED");
        checkout.setReturnedAt(LocalDateTime.now());
        checkout.setConditionOnReturn(req != null && req.getConditionOnReturn() != null && !req.getConditionOnReturn().isBlank()
                ? req.getConditionOnReturn().toUpperCase()
                : "GOOD");
        if (req != null && req.getNotes() != null && !req.getNotes().isBlank()) {
            checkout.setNotes(req.getNotes());
        }
        return mapCheckout(checkoutRepository.save(checkout));
    }

    // ---- CATERING & DIETARY ORDERS ----
    @Transactional(readOnly = true)
    public List<CateringOrderDTO> getAllCateringOrders() {
        return cateringRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::mapCatering)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<CateringOrderDTO> getCateringByMeeting(Long meetingId) {
        return cateringRepository.findByMeeting_MeetingIdOrderByCreatedAtDesc(meetingId).stream()
                .map(this::mapCatering)
                .collect(Collectors.toList());
    }

    public CateringOrderDTO createCateringOrder(CateringCreateRequest req) {
        User requester = getCurrentUser();
        Meeting meeting = meetingRepository.findById(req.getMeetingId())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + req.getMeetingId()));
        Vendor vendor = req.getVendorId() != null
                ? vendorRepository.findById(req.getVendorId()).orElse(null)
                : null;

        double estCost = req.getEstimatedCost() != null ? req.getEstimatedCost() : 0.0;
        if (req.getBudgetCap() != null && req.getBudgetCap() > 0 && estCost > req.getBudgetCap()) {
            throw new BadRequestException("Estimated catering cost ($" + estCost + ") exceeds budget cap ($" + req.getBudgetCap() + ").");
        }

        CateringOrder order = CateringOrder.builder()
                .meeting(meeting)
                .requestedBy(requester)
                .vendor(vendor)
                .headcount(req.getHeadcount() != null && req.getHeadcount() > 0 ? req.getHeadcount() : 5)
                .budgetCap(req.getBudgetCap())
                .estimatedCost(estCost)
                .menuNotes(req.getMenuNotes())
                .dietaryNotes(req.getDietaryNotes())
                .status("REQUESTED")
                .build();
        return mapCatering(cateringRepository.save(order));
    }

    public CateringOrderDTO updateCateringStatus(Long orderId, String status) {
        CateringOrder order = cateringRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Catering order not found with ID: " + orderId));
        order.setStatus(status.trim().toUpperCase());
        return mapCatering(cateringRepository.save(order));
    }

    // ---- HOUSEKEEPING QUEUE ----
    @Transactional(readOnly = true)
    public List<HousekeepingTaskDTO> getAllHousekeepingTasks() {
        return housekeepingRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::mapHousekeeping)
                .collect(Collectors.toList());
    }

    public HousekeepingTaskDTO createHousekeepingTask(HousekeepingCreateRequest req) {
        Room room = roomRepository.findById(req.getRoomId())
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + req.getRoomId()));
        Meeting meeting = req.getMeetingId() != null
                ? meetingRepository.findById(req.getMeetingId()).orElse(null)
                : null;
        Staff staff = req.getAssignedStaffId() != null
                ? staffRepository.findById(req.getAssignedStaffId()).orElse(null)
                : null;

        HousekeepingTask task = HousekeepingTask.builder()
                .room(room)
                .meeting(meeting)
                .assignedStaff(staff)
                .title(req.getTitle().trim())
                .checklistNotes(req.getChecklistNotes())
                .priority(req.getPriority() != null && !req.getPriority().isBlank() ? req.getPriority().toUpperCase() : "NORMAL")
                .status("PENDING")
                .scheduledFor(req.getScheduledFor() != null ? req.getScheduledFor() : LocalDateTime.now())
                .build();
        return mapHousekeeping(housekeepingRepository.save(task));
    }

    public HousekeepingTaskDTO updateHousekeepingStatus(Long taskId, String status) {
        HousekeepingTask task = housekeepingRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Housekeeping task not found with ID: " + taskId));
        String normalized = status.trim().toUpperCase();
        task.setStatus(normalized);
        if ("COMPLETED".equals(normalized)) {
            task.setCompletedAt(LocalDateTime.now());
        } else {
            task.setCompletedAt(null);
        }
        return mapHousekeeping(housekeepingRepository.save(task));
    }

    private VendorDTO mapVendor(Vendor v) {
        return VendorDTO.builder()
                .vendorId(v.getVendorId())
                .name(v.getName())
                .category(v.getCategory())
                .contactName(v.getContactName())
                .phone(v.getPhone())
                .email(v.getEmail())
                .slaNotes(v.getSlaNotes())
                .status(v.getStatus())
                .createdAt(v.getCreatedAt())
                .build();
    }

    private EquipmentCheckoutDTO mapCheckout(EquipmentCheckout c) {
        return EquipmentCheckoutDTO.builder()
                .checkoutId(c.getCheckoutId())
                .materialId(c.getMaterial().getMaterialId())
                .materialName(c.getMaterial().getName())
                .materialType(c.getMaterial().getType() != null ? c.getMaterial().getType().name() : null)
                .meetingId(c.getMeeting() != null ? c.getMeeting().getMeetingId() : null)
                .meetingTitle(c.getMeeting() != null ? c.getMeeting().getTitle() : null)
                .checkedOutById(c.getCheckedOutBy().getUserId())
                .checkedOutByName(c.getCheckedOutBy().getName())
                .quantity(c.getQuantity())
                .status(c.getStatus())
                .conditionOnReturn(c.getConditionOnReturn())
                .notes(c.getNotes())
                .checkedOutAt(c.getCheckedOutAt())
                .dueReturnAt(c.getDueReturnAt())
                .returnedAt(c.getReturnedAt())
                .build();
    }

    private CateringOrderDTO mapCatering(CateringOrder o) {
        return CateringOrderDTO.builder()
                .orderId(o.getOrderId())
                .meetingId(o.getMeeting().getMeetingId())
                .meetingTitle(o.getMeeting().getTitle())
                .requestedById(o.getRequestedBy().getUserId())
                .requestedByName(o.getRequestedBy().getName())
                .vendorId(o.getVendor() != null ? o.getVendor().getVendorId() : null)
                .vendorName(o.getVendor() != null ? o.getVendor().getName() : null)
                .headcount(o.getHeadcount())
                .budgetCap(o.getBudgetCap())
                .estimatedCost(o.getEstimatedCost())
                .menuNotes(o.getMenuNotes())
                .dietaryNotes(o.getDietaryNotes())
                .status(o.getStatus())
                .createdAt(o.getCreatedAt())
                .build();
    }

    private HousekeepingTaskDTO mapHousekeeping(HousekeepingTask t) {
        return HousekeepingTaskDTO.builder()
                .taskId(t.getTaskId())
                .roomId(t.getRoom().getRoomId())
                .roomName(t.getRoom().getName())
                .meetingId(t.getMeeting() != null ? t.getMeeting().getMeetingId() : null)
                .meetingTitle(t.getMeeting() != null ? t.getMeeting().getTitle() : null)
                .assignedStaffId(t.getAssignedStaff() != null ? t.getAssignedStaff().getStaffId() : null)
                .assignedStaffName(t.getAssignedStaff() != null ? t.getAssignedStaff().getName() : null)
                .title(t.getTitle())
                .checklistNotes(t.getChecklistNotes())
                .priority(t.getPriority())
                .status(t.getStatus())
                .scheduledFor(t.getScheduledFor())
                .completedAt(t.getCompletedAt())
                .createdAt(t.getCreatedAt())
                .build();
    }
}
