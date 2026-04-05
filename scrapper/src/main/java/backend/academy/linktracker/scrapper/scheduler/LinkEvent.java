package backend.academy.linktracker.scrapper.scheduler;

import java.time.Instant;

public record LinkEvent(
        String source, // "GitHub" | "StackOverflow"
        String type, // "Issue" | "Pull Request" | "Answer" | "Comment"
        String title, // Issue/PR title OR Question title
        String user, // login/display_name
        Instant createdAt,
        String preview // первые 200 символов
        ) {}
