package io.github.pavelvoid.linktracker.bot.service;

import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.bot.service.exception.LinkUpdateValidationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LinkUpdateProcessor {

    private final LinkUpdateNotificationService notificationService;
    private final Validator validator;

    public void process(LinkUpdate update) {
        if (update == null) {
            throw new LinkUpdateValidationException("Пустое сообщение");
        }

        Set<ConstraintViolation<LinkUpdate>> violations = validator.validate(update);
        if (!violations.isEmpty()) {
            throw new LinkUpdateValidationException(formatViolations(violations));
        }

        notificationService.dispatch(update);
    }

    private String formatViolations(Set<ConstraintViolation<LinkUpdate>> violations) {
        return violations.stream()
                .map(v -> v.getPropertyPath() + " " + v.getMessage())
                .collect(Collectors.joining(", "));
    }
}
