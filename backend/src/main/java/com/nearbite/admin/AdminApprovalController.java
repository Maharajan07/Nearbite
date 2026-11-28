package com.nearbite.admin;

import com.nearbite.vendor.ApprovalStatus;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminApprovalController {

    private final AdminApprovalService adminApprovalService;

    public AdminApprovalController(AdminApprovalService adminApprovalService) {
        this.adminApprovalService = adminApprovalService;
    }

    @GetMapping("/approvals")
    public ResponseEntity<AdminApprovalService.ApprovalsOverview> listApprovals(
            @RequestParam(required = false) ApprovalStatus status) {
        return ResponseEntity.ok(adminApprovalService.listApprovals(status));
    }

    @PostMapping("/vendors/{id}/approve")
    public ResponseEntity<AdminApprovalService.VendorApprovalView> approveVendor(@PathVariable UUID id) {
        return ResponseEntity.ok(adminApprovalService.updateVendorStatus(id, ApprovalStatus.APPROVED));
    }

    @PostMapping("/vendors/{id}/suspend")
    public ResponseEntity<AdminApprovalService.VendorApprovalView> suspendVendor(@PathVariable UUID id) {
        return ResponseEntity.ok(adminApprovalService.updateVendorStatus(id, ApprovalStatus.SUSPENDED));
    }

    @PostMapping("/riders/{id}/approve")
    public ResponseEntity<AdminApprovalService.RiderApprovalView> approveRider(@PathVariable UUID id) {
        return ResponseEntity.ok(adminApprovalService.updateRiderStatus(id, ApprovalStatus.APPROVED));
    }

    @PostMapping("/riders/{id}/suspend")
    public ResponseEntity<AdminApprovalService.RiderApprovalView> suspendRider(@PathVariable UUID id) {
        return ResponseEntity.ok(adminApprovalService.updateRiderStatus(id, ApprovalStatus.SUSPENDED));
    }
}
