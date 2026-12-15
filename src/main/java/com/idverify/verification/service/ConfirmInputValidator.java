package com.idverify.verification.service;

import com.idverify.exception.ErrorResponse;
import com.idverify.exception.InvalidRequestException;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdentityFields;
import com.idverify.verification.dto.ConfirmInput;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Validates and normalizes user-confirmed identity values. Error messages never echo the submitted values.
 */
@Component
public class ConfirmInputValidator {

    static final int MAX_NAME_LENGTH = 50;
    private static final Pattern SEPARATORS = Pattern.compile("[\\s.\\-]");
    private static final Pattern RRN = Pattern.compile("\\d{13}");
    private static final Pattern DRIVER_LICENSE = Pattern.compile("\\d{12}");
    private static final DateTimeFormatter ISSUE_DATE = DateTimeFormatter.ofPattern("uuuuMMdd")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final Clock clock;

    public ConfirmInputValidator(Clock clock) {
        this.clock = clock;
    }

    public IdentityFields validate(ConfirmInput input, IdCardType idCardType) {
        List<ErrorResponse.FieldErrorDetail> errors = new ArrayList<>();

        String name = input.getName() == null ? null : input.getName().trim();
        if (name == null || name.isEmpty()) {
            errors.add(new ErrorResponse.FieldErrorDetail("name", "must not be blank"));
        } else if (name.length() > MAX_NAME_LENGTH) {
            errors.add(new ErrorResponse.FieldErrorDetail("name", "must be at most " + MAX_NAME_LENGTH + " characters"));
        }

        String rrn = strip(input.getResidentRegistrationNumber());
        if (rrn == null || !RRN.matcher(rrn).matches()) {
            errors.add(new ErrorResponse.FieldErrorDetail("residentRegistrationNumber", "must be 13 digits"));
        }

        String issueDate = strip(input.getIssueDate());
        if (issueDate == null) {
            errors.add(new ErrorResponse.FieldErrorDetail("issueDate", "must be yyyyMMdd"));
        } else {
            try {
                LocalDate parsed = LocalDate.parse(issueDate, ISSUE_DATE);
                if (parsed.isAfter(LocalDate.now(clock.withZone(KST)))) {
                    errors.add(new ErrorResponse.FieldErrorDetail("issueDate", "must not be in the future"));
                }
            } catch (DateTimeParseException ex) {
                errors.add(new ErrorResponse.FieldErrorDetail("issueDate", "must be a valid yyyyMMdd date"));
            }
        }

        String driverLicense = null;
        if (idCardType == IdCardType.DRIVER_LICENSE) {
            driverLicense = strip(input.getDriverLicenseNumber());
            if (driverLicense == null || !DRIVER_LICENSE.matcher(driverLicense).matches()) {
                errors.add(new ErrorResponse.FieldErrorDetail("driverLicenseNumber", "must be 12 digits"));
            }
        }

        if (!errors.isEmpty()) {
            throw new InvalidRequestException("Confirmed identity values are invalid.", errors);
        }
        return new IdentityFields(name, rrn, issueDate, driverLicense);
    }

    private static String strip(String raw) {
        if (raw == null) {
            return null;
        }
        String stripped = SEPARATORS.matcher(raw).replaceAll("");
        return stripped.isEmpty() ? null : stripped;
    }
}
