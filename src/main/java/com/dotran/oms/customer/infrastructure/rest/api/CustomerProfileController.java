package com.dotran.oms.customer.infrastructure.rest.api;

import com.dotran.oms.core.annotation.WebAdapter;
import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.application.dto.SavedProfile;
import com.dotran.oms.customer.application.usecase.DeleteProfileUseCase;
import com.dotran.oms.customer.application.usecase.GetProfileUseCase;
import com.dotran.oms.customer.application.usecase.SaveProfileUseCase;
import com.dotran.oms.customer.infrastructure.rest.dto.ProfileResponse;
import com.dotran.oms.customer.infrastructure.rest.dto.SaveProfileRequest;
import com.dotran.oms.customer.infrastructure.rest.mapper.ProfileRestMapper;
import com.dotran.oms.customer.infrastructure.security.CurrentCustomer;
import com.dotran.oms.customer.infrastructure.security.SecurityConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in customer's own profile. The answers and their order: oms-workspace {@code integration.md}. */
@WebAdapter
@RestController
@RequestMapping("/v1/customer/me")
@RequiredArgsConstructor
@Tag(name = "Customer profile")
@SecurityRequirement(name = SecurityConfig.BEARER)
public class CustomerProfileController {

    /** The user the page was loaded for. Not required here: the mapper reports it together with the wrong fields. */
    static final String EXPECTED_USER = "X-Expected-User";

    private final GetProfileUseCase getProfile;
    private final SaveProfileUseCase saveProfile;
    private final DeleteProfileUseCase deleteProfile;

    @GetMapping
    @Operation(summary = "Read my profile", description = "404 CUSTOMER_PROFILE_NOT_FOUND when there is none")
    public ProfileResponse get(@CurrentCustomer CustomerId customerId) {
        return ProfileRestMapper.toResponse(getProfile.get(customerId));
    }

    @PutMapping
    @Operation(summary = "Create or change my profile", description = "201 created; 200 changed, or already the same; "
            + "404 CUSTOMER_PROFILE_NOT_FOUND; 409 PROFILE_CHANGED or SIGNED_IN_USER_CHANGED (nothing written)")
    public ResponseEntity<ProfileResponse> save(@CurrentCustomer CustomerId customerId,
                                                @RequestHeader(name = EXPECTED_USER, required = false) String expectedUser,
                                                @RequestBody SaveProfileRequest request) {
        SavedProfile saved = saveProfile.save(ProfileRestMapper.toCommand(customerId, expectedUser, request));
        return ResponseEntity.status(saved.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ProfileRestMapper.toResponse(saved.profile()));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete my profile", description = "204, also when there is none; the login stays")
    public void delete(@CurrentCustomer CustomerId customerId,
                       @RequestHeader(name = EXPECTED_USER, required = false) String expectedUser) {
        deleteProfile.delete(ProfileRestMapper.toCommand(customerId, expectedUser));
    }
}
