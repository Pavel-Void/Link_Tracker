package io.github.pavelvoid.linktracker.bot.telegram.tracking;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.client.ScrapperClient;
import io.github.pavelvoid.linktracker.bot.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.bot.telegram.state.UserState;
import io.github.pavelvoid.linktracker.bot.telegram.state.UserStateStorage;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;

@Slf4j
@Component
@RequiredArgsConstructor
public class DialogHandler {

    private final TelegramBot telegramBot;
    private final UserStateStorage stateStorage;
    private final ScrapperClient scrapperClient;

    public boolean handle(Message message) {
        long chatId = message.chat().id();
        UserState state = stateStorage.getState(chatId);

        if (state == UserState.IDLE) {
            return false;
        }

        String text = message.text() != null ? message.text().trim() : "";

        if (text.startsWith("/") && !text.equalsIgnoreCase("/skip")) {
            stateStorage.clear(chatId);
            if (!text.equalsIgnoreCase("/cancel")) {
                telegramBot.execute(new SendMessage(chatId, "Текущая операция отменена. Выполняется команда..."));
            }
            return false;
        }

        return switch (state) {
            case AWAITING_LINK -> handleAwaitingLink(chatId, text);
            case AWAITING_TAGS -> handleAwaitingTags(chatId, text);
            default -> false;
        };
    }

    private boolean handleAwaitingLink(long chatId, String text) {
        if (text.isBlank()) {
            telegramBot.execute(new SendMessage(chatId, "Ссылка не может быть пустой."));
            return true;
        }
        stateStorage.setPendingLink(chatId, text);
        stateStorage.setState(chatId, UserState.AWAITING_TAGS);
        telegramBot.execute(new SendMessage(
                chatId, "Введите теги через запятую (например: работа, баг) или отправьте /skip для пропуска."));
        return true;
    }

    private boolean handleAwaitingTags(long chatId, String text) {
        String link = stateStorage.getPendingLink(chatId);

        if (link == null) {
            stateStorage.clear(chatId);
            telegramBot.execute(
                    new SendMessage(chatId, "Произошла ошибка состояния. Попробуйте начать заново с /track"));
            return true;
        }

        List<String> tags = List.of();

        if (!text.equalsIgnoreCase("/skip") && !text.isBlank()) {
            tags = Arrays.stream(text.split(","))
                    .map(String::trim)
                    .filter(t -> !t.isBlank())
                    .toList();
        }

        log.atInfo()
                .addKeyValue("event", "track_add_link")
                .addKeyValue("chatId", chatId)
                .log("Добавление ссылки");

        try {
            scrapperClient.addLink(chatId, new AddLinkRequest(link, tags));
            stateStorage.clear(chatId);
            telegramBot.execute(new SendMessage(chatId, "Ссылка добавлена в отслеживание: " + link));
        } catch (HttpClientErrorException.Conflict e) {
            stateStorage.clear(chatId);
            telegramBot.execute(new SendMessage(chatId, "Ссылка уже отслеживается."));
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().is4xxClientError() && e.getStatusCode().value() != 429) {
                stateStorage.clear(chatId);
                telegramBot.execute(new SendMessage(chatId, "Произошла ошибка при добавлении ссылки."));
                return true;
            }
            throw e;
        } catch (Exception e) {
            log.atError()
                    .addKeyValue("event", "track_error")
                    .addKeyValue("chatId", chatId)
                    .setCause(e)
                    .log("Ошибка при добавлении ссылки");
            throw new IllegalStateException("Ошибка при добавлении ссылки", e);
        }
        return true;
    }
}
