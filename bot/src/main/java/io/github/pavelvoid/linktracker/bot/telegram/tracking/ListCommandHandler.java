package io.github.pavelvoid.linktracker.bot.telegram.tracking;

import static io.github.pavelvoid.linktracker.bot.telegram.TelegramCommand.LIST;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.client.ScrapperClient;
import io.github.pavelvoid.linktracker.bot.dto.LinkResponse;
import io.github.pavelvoid.linktracker.bot.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.bot.telegram.CommandHandler;
import io.github.pavelvoid.linktracker.bot.telegram.TelegramText;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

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
        String argument = parts.length == 2 ? parts[1].trim() : "";
        long after = 0;
        if (argument.startsWith("--after ")) {
            String[] cursorAndTag = argument.substring(8).trim().split("\\s+", 2);
            try {
                after = Long.parseLong(cursorAndTag[0]);
                if (after < 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                telegramBot.execute(new SendMessage(chatId, "Укажите номер из предыдущей страницы после --after."));
                return;
            }
            argument = cursorAndTag.length == 2 ? cursorAndTag[1] : "";
        }
        String filterTag = argument.isEmpty() ? null : argument;

        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "list")
                .addKeyValue("chatId", chatId)
                .log("Запрос списка ссылок");

        try {
            ListLinksResponse response = scrapperClient.getLinks(chatId, filterTag, after);
            if (response == null || response.links() == null || response.links().isEmpty()) {
                String empty = filterTag == null
                        ? "У вас нет отслеживаемых ссылок на этой странице."
                        : "Нет ссылок с тегом: " + filterTag;
                telegramBot.execute(new SendMessage(chatId, empty));
                return;
            }

            List<LinkResponse> links = response.links();

            StringBuilder sb = new StringBuilder("Отслеживаемые ссылки:\n");
            for (LinkResponse link : links) {
                sb.append("• ").append(link.url());
                if (link.tags() != null && !link.tags().isEmpty()) {
                    sb.append(" [").append(String.join(", ", link.tags())).append("]");
                }
                sb.append("\n");
            }
            if (response.nextAfter() != null) {
                sb.append("\nСледующая страница: /list --after ").append(response.nextAfter());
                if (filterTag != null) sb.append(" ").append(filterTag);
            }
            for (String part : TelegramText.split(sb.toString())) {
                telegramBot.execute(new SendMessage(chatId, part));
            }
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 429) throw e;
            telegramBot.execute(new SendMessage(chatId, "Произошла ошибка при получении списка ссылок."));
        }
    }
}
