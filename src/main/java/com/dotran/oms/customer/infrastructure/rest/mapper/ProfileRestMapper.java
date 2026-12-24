package com.dotran.oms.customer.infrastructure.rest.mapper;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.application.command.DeleteProfileCmd;
import com.dotran.oms.customer.application.command.SaveProfileCmd;
import com.dotran.oms.customer.domain.exception.InvalidFieldException;
import com.dotran.oms.customer.domain.model.CustomerName;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import com.dotran.oms.customer.domain.model.PhoneNumber;
import com.dotran.oms.customer.domain.model.ProfileRevision;
import com.dotran.oms.customer.infrastructure.rest.dto.ProfileResponse;
import com.dotran.oms.customer.infrastructure.rest.dto.SaveProfileRequest;
import com.dotran.oms.customer.infrastructure.rest.exception.InvalidRequestException;
import com.dotran.oms.customer.infrastructure.security.CustomerIds;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Requests to commands: every wrong value is reported in one answer. */
@UtilityClass
public class ProfileRestMapper {

    public static SaveProfileCmd toCommand(CustomerId customerId, String expectedUser, SaveProfileRequest request) {
        List<String> errors = new ArrayList<>();
        CustomerId expected = check(errors, () -> expectedUser(expectedUser));
        CustomerName name = check(errors, () -> new CustomerName(request.name()));
        PhoneNumber phone = check(errors, () -> new PhoneNumber(request.phone()));
        refuseIfAny(errors);
        return new SaveProfileCmd(customerId, expected, name, phone,
                request.revision() == null ? null : new ProfileRevision(request.revision()));
    }

    public static DeleteProfileCmd toCommand(CustomerId customerId, String expectedUser) {
        List<String> errors = new ArrayList<>();
        CustomerId expected = check(errors, () -> expectedUser(expectedUser));
        refuseIfAny(errors);
        return new DeleteProfileCmd(customerId, expected);
    }

    public static ProfileResponse toResponse(CustomerProfile profile) {
        return new ProfileResponse(profile.customerId().getValue(), profile.name().value(), profile.phone().value(),
                profile.revision().value());
    }

    private static CustomerId expectedUser(String header) {
        return CustomerIds.parse(header).orElseThrow(
                () -> new InvalidFieldException("The header X-Expected-User must be the id of the user the page shows"));
    }

    private static <T> T check(List<String> errors, Supplier<T> value) {
        try {
            return value.get();
        } catch (InvalidFieldException e) {
            errors.add(e.getMessage());
            return null;
        }
    }

    private static void refuseIfAny(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new InvalidRequestException(errors);
        }
    }
}
