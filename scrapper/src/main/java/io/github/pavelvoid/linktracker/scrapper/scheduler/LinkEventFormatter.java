package io.github.pavelvoid.linktracker.scrapper.scheduler;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class LinkEventFormatter {

    public String format(List<LinkEvent> events) {
        if (events == null || events.isEmpty()) return null;

        StringBuilder sb = new StringBuilder();
        sb.append("Найдены обновления: ").append(events.size()).append("\n\n");

        for (int i = 0; i < events.size(); i++) {
            LinkEvent e = events.get(i);
            sb.append("#").append(i + 1).append("\n");
            sb.append("Источник: ").append(e.source()).append("\n");
            sb.append("Тип: ").append(e.type()).append("\n");
            sb.append("Тема: ").append(nullToDash(e.title())).append("\n");
            sb.append("Пользователь: ").append(nullToDash(e.user())).append("\n");
            sb.append("Время: ")
                    .append(e.createdAt() != null ? e.createdAt().toString() : "-")
                    .append("\n");
            sb.append("Превью: ").append(nullToDash(e.preview())).append("\n");

            if (i < events.size() - 1) sb.append("\n");
        }

        return sb.toString();
    }

    private String nullToDash(String s) {
        return (s == null || s.isBlank()) ? "-" : s;
    }
}
