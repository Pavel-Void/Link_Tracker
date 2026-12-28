package io.github.pavelvoid.linktracker.bot.telegram;

import static io.github.pavelvoid.linktracker.bot.telegram.TelegramCommand.START;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.client.ScrapperClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;

@Slf4j
@Component
@RequiredArgsConstructor
public class StartCommandHandler implements CommandHandler {

    private final TelegramBot telegramBot;
    private final ScrapperClient scrapperClient;

    @Override
    public boolean supports(String command) {
        return START.command().equalsIgnoreCase(command);
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "start")
                .addKeyValue("chatId", chatId)
                .log("Регистрация пользователя");
        try {
            scrapperClient.registerChat(chatId);
            telegramBot.execute(new SendMessage(
                    chatId,
                    "Добро пожаловать! Я бот для отслеживания ссылок.\n"
                            + "Используйте /help для просмотра доступных команд."));
        } catch (HttpClientErrorException.Conflict e) {
            telegramBot.execute(new SendMessage(
                    chatId, "Вы уже зарегистрированы. Используйте /help для просмотра доступных команд."));
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().is4xxClientError() && e.getStatusCode().value() != 429) {
                telegramBot.execute(new SendMessage(chatId, "Произошла ошибка при регистрации чата."));
                return;
            }
            throw e;
        } catch (Exception e) {
            log.atError()
                    .addKeyValue("event", "start_error")
                    .addKeyValue("chatId", chatId)
                    .setCause(e)
                    .log("Ошибка при регистрации чата");
            throw new IllegalStateException("Ошибка при регистрации чата", e);
        }
    }
}
