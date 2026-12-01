package com.nearbite.user;

import com.nearbite.auth.AuthenticatedUser;
import com.nearbite.common.error.ApiException;
import com.nearbite.common.validation.TextSanitizer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/addresses")
@PreAuthorize("hasRole('CUSTOMER')")
public class AddressController {

    public record CreateAddressRequest(
            @NotBlank @Size(min = 1, max = 50) String label,
            @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double lng,
            @NotBlank @Size(min = 3, max = 255) String landmarkText,
            @Size(max = 500) String fullText,
            boolean isDefault
    ) {
    }

    public record AddressView(
            UUID id,
            String label,
            double lat,
            double lng,
            String landmarkText,
            String fullText,
            boolean isDefault
    ) {
    }

    private final AddressRepository addressRepository;

    public AddressController(AddressRepository addressRepository) {
        this.addressRepository = addressRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<List<AddressView>> list(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(
                addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(principal.userId())
                        .stream()
                        .map(AddressController::toView)
                        .toList());
    }

    @PostMapping
    @Transactional
    public ResponseEntity<AddressView> create(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateAddressRequest req) {
        if (req.isDefault()) {
            List<Address> existing = addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(principal.userId());
            existing.forEach(a -> a.setDefault(false));
            addressRepository.saveAll(existing);
        }

        Address address = new Address();
        address.setUserId(principal.userId());
        address.setLabel(TextSanitizer.sanitizeRequired(req.label(), 1, 50, "Label"));
        address.setLat(req.lat());
        address.setLng(req.lng());
        address.setLandmarkText(TextSanitizer.sanitizeRequired(req.landmarkText(), 3, 255, "Landmark"));
        address.setFullText(TextSanitizer.sanitize(req.fullText(), 500));
        address.setDefault(req.isDefault());
        address = addressRepository.saveAndFlush(address);

        return ResponseEntity.status(HttpStatus.CREATED).body(toView(address));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        Address address = addressRepository.findByIdAndUserId(id, principal.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "Address not found"));
        addressRepository.delete(address);
        return ResponseEntity.noContent().build();
    }

    public static AddressView toView(Address a) {
        return new AddressView(
                a.getId(),
                a.getLabel(),
                a.getLat(),
                a.getLng(),
                a.getLandmarkText(),
                a.getFullText(),
                a.isDefault());
    }
}
