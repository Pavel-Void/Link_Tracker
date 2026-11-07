package io.github.pavelvoid.linktracker.bot.telegram.tracking;

import static io.github.pavelvoid.linktracker.bot.telegram.TelegramCommand.LIST;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.client.ScrapperClient;
import io.github.pavelvoid.linktracker.bot.dto.LinkResponse;
import io.github.pavelvoid.linktracker.bot.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.bot.telegram.CommandHandler;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ListCommandHandler implements CommandHandler {

    private final TelegramBot telegramBot;
    private final ScrapperClient scrapperClient;

    @Override
    public boolean supports(String command) {
        return LIST.command().equalsIgnoreCase(command);
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        String text = message.text().trim();
        String[] parts = text.split("\\s+", 2);
        String filterTag = parts.length >= 2 ? parts[1].trim() : null;

        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "list")
                .addKeyValue("chatId", chatId)
                .addKeyValue("filterTag", filterTag)
                .log("Запрос списка ссылок");

        try {
            ListLinksResponse response = scrapperClient.getLinks(chatId);
            if (response == null || response.links() == null || response.links().isEmpty()) {
                telegramBot.execute(new SendMessage(chatId, "У вас нет отслеживаемых ссылок."));
                return;
            }

            List<LinkResponse> links = response.links();
            if (filterTag != null) {
                final String tag = filterTag;
                links = links.stream()
                        .filter(l -> l.tags() != null && l.tags().contains(tag))
                        .toList();
            }

            if (links.isEmpty()) {
                telegramBot.execute(new SendMessage(chatId, "Нет ссылок с тегом: " + filterTag));
                return;
            }

            StringBuilder sb = new StringBuilder("Отслеживаемые ссылки:\n");
            for (LinkResponse link : links) {
                sb.append("• ").append(link.url());
                if (link.tags() != null && !link.tags().isEmpty()) {
                    sb.append(" [").append(String.join(", ", link.tags())).append("]");
                }
                sb.append("\n");
            }
            telegramBot.execute(new SendMessage(chatId, sb.toString()));
        } catch (Exception e) {
            log.atError()
                    .addKeyValue("event", "list_error")
                    .addKeyValue("chatId", chatId)
                    .setCause(e)
                    .log("Ошибка при получении списка ссылок");
            telegramBot.execute(new SendMessage(chatId, "Произошла ошибка при получении списка ссылок."));
        }
    }
}
