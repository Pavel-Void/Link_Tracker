package backend.academy.linktracker.bot.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record LinkUpdate(
        @NotNull Long id,
        @NotNull String url,
        String description,
        @NotNull @NotEmpty List<Long> tgChatIds) {}
