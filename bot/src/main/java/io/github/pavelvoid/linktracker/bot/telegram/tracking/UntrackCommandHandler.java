package io.github.pavelvoid.linktracker.bot.telegram.tracking;

import static io.github.pavelvoid.linktracker.bot.telegram.TelegramCommand.UNTRACK;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.client.ScrapperClient;
import io.github.pavelvoid.linktracker.bot.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.bot.telegram.CommandHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;

@Slf4j
@Component
@RequiredArgsConstructor
public class UntrackCommandHandler implements CommandHandler {

    private final TelegramBot telegramBot;
    private final ScrapperClient scrapperClient;

    @Override
    public boolean supports(String command) {
        return UNTRACK.command().equalsIgnoreCase(command);
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        String text = message.text().trim();
        String[] parts = text.split("\\s+", 2);

        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "untrack")
                .addKeyValue("chatId", chatId)
                .log("Удаление ссылки из отслеживания");

        if (parts.length < 2 || parts[1].isBlank()) {
            telegramBot.execute(new SendMessage(chatId, "Использование: /untrack <ссылка>"));
            return;
        }

        String link = parts[1].trim();
        try {
            scrapperClient.removeLink(chatId, new RemoveLinkRequest(link));
            telegramBot.execute(new SendMessage(chatId, "Ссылка удалена из отслеживания: " + link));
        } catch (HttpClientErrorException.NotFound e) {
            telegramBot.execute(new SendMessage(chatId, "Ссылка не найдена: " + link));
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().is4xxClientError() && e.getStatusCode().value() != 429) {
                telegramBot.execute(new SendMessage(chatId, "Произошла ошибка при удалении ссылки."));
                return;
            }
            throw e;
        } catch (Exception e) {
            log.atError()
                    .addKeyValue("event", "untrack_error")
                    .addKeyValue("chatId", chatId)
                    .setCause(e)
                    .log("Ошибка при удалении ссылки");
            throw new IllegalStateException("Ошибка при удалении ссылки", e);
        }
    }
}
