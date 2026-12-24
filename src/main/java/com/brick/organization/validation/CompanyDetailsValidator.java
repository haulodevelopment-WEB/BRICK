package com.brick.organization.validation;

import com.brick.organization.dto.CompanyDetailsRequest;
import com.brick.provisioning.dto.ValidationGroups;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Year;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Shared validator for CompanyDetailsRequest used identically by both
 * ORGANIZATION registration (POST /api/setup/register) and conversion
 * (POST /api/organization/convert).
 */
@Component
@RequiredArgsConstructor
public class CompanyDetailsValidator {

    private final Validator validator;

    public Map<String, String> validate(CompanyDetailsRequest company, String prefix) {
        Map<String, String> errors = new LinkedHashMap<>();
        String keyPrefix = (prefix != null && !prefix.isBlank()) ? prefix + "." : "";

        if (company == null) {
            errors.put(keyPrefix.isEmpty() ? "company" : keyPrefix.substring(0, keyPrefix.length() - 1),
                    "Company details are required");
            return errors;
        }

        Set<ConstraintViolation<CompanyDetailsRequest>> violations =
                validator.validate(company, ValidationGroups.Organization.class, jakarta.validation.groups.Default.class);
        for (ConstraintViolation<CompanyDetailsRequest> v : violations) {
            errors.putIfAbsent(keyPrefix + v.getPropertyPath().toString(), v.getMessage());
        }

        if (company.getYearEstablished() != null) {
            int currentYear = Year.now().getValue();
            if (company.getYearEstablished() < 1800 || company.getYearEstablished() > currentYear) {
                errors.putIfAbsent(keyPrefix + "yearEstablished",
                        "Year established must be between 1800 and " + currentYear);
            }
        }
        return errors;
    }
}
