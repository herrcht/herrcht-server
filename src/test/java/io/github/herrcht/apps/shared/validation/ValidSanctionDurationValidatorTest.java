package io.github.herrcht.apps.shared.validation;

import io.github.herrcht.apps.moderation.domain.SanctionType;
import io.github.herrcht.apps.moderation.web.dto.IssueSanctionRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidSanctionDurationValidatorTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    @DisplayName("Should accept WARNING and PERMANENT_BAN without durationMinutes")
    void shouldAcceptPermanentOrWarningWithoutDuration() {
        var warningReq = new IssueSanctionRequest(
                "PilotOne", SanctionType.WARNING, null, "First formal warning.", null, null
        );
        var permBanReq = new IssueSanctionRequest(
                "PilotOne", SanctionType.PERMANENT_BAN, null, "Repeated cheating.", null, null
        );

        assertTrue(validator.validate(warningReq).isEmpty());
        assertTrue(validator.validate(permBanReq).isEmpty());
    }

    @Test
    @DisplayName("Should reject WARNING and PERMANENT_BAN when durationMinutes is provided")
    void shouldRejectPermanentOrWarningWithDuration() {
        var warningWithDuration = new IssueSanctionRequest(
                "PilotOne", SanctionType.WARNING, 60, "Invalid duration on warning.", null, null
        );
        var permBanWithDuration = new IssueSanctionRequest(
                "PilotOne", SanctionType.PERMANENT_BAN, 1440, "Invalid duration on perm ban.", null, null
        );

        Set<ConstraintViolation<IssueSanctionRequest>> v1 = validator.validate(warningWithDuration);
        Set<ConstraintViolation<IssueSanctionRequest>> v2 = validator.validate(permBanWithDuration);

        assertFalse(v1.isEmpty());
        assertTrue(v1.stream().anyMatch(v -> v.getPropertyPath().toString().equals("durationMinutes")));

        assertFalse(v2.isEmpty());
        assertTrue(v2.stream().anyMatch(v -> v.getPropertyPath().toString().equals("durationMinutes")));
    }

    @Test
    @DisplayName("Should require positive durationMinutes within bounds for CHAT_MUTE and TEMPORARY_BAN")
    void shouldValidateTemporarySanctionDurations() {
        var validMute = new IssueSanctionRequest(
                "PilotOne", SanctionType.CHAT_MUTE, 30, "Flooding global chat.", null, null
        );
        var validTempBan = new IssueSanctionRequest(
                "PilotOne", SanctionType.TEMPORARY_BAN, 10080, "7-day suspension.", null, null
        );
        assertTrue(validator.validate(validMute).isEmpty());
        assertTrue(validator.validate(validTempBan).isEmpty());

        var missingDuration = new IssueSanctionRequest(
                "PilotOne", SanctionType.CHAT_MUTE, null, "Missing duration.", null, null
        );
        var zeroDuration = new IssueSanctionRequest(
                "PilotOne", SanctionType.TEMPORARY_BAN, 0, "Zero duration.", null, null
        );
        var excessiveDuration = new IssueSanctionRequest(
                "PilotOne", SanctionType.TEMPORARY_BAN, 600_000, "Over 1 year.", null, null
        );

        assertFalse(validator.validate(missingDuration).isEmpty());
        assertFalse(validator.validate(zeroDuration).isEmpty());
        assertFalse(validator.validate(excessiveDuration).isEmpty());
    }
}