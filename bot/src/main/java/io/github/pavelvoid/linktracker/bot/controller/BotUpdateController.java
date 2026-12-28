package io.github.pavelvoid.linktracker.bot.controller;

import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.bot.service.LinkUpdateNotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        prefix = "app.notifications",
        name = "transport",
        havingValue = "http")
@RequestMapping("/updates")
@RequiredArgsConstructor
public class BotUpdateController {

    private final LinkUpdateNotificationService notificationService;

    @PostMapping
    public ResponseEntity<Void> receiveUpdate(@Valid @RequestBody LinkUpdate update) {
        log.atInfo().addKeyValue("event", "update_received").log("Получено обновление от Scrapper");

        try {
            notificationService.dispatch(update);
        } catch (IllegalArgumentException e) {
            log.atWarn().addKeyValue("event", "update_invalid").log("Получено невалидное обновление");
            return ResponseEntity.badRequest().build();
        }

        return ResponseEntity.ok().build();
    }
}
