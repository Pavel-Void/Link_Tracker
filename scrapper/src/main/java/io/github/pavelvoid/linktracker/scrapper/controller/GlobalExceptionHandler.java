package io.github.pavelvoid.linktracker.scrapper.controller;

import io.github.pavelvoid.linktracker.scrapper.exception.ChatAlreadyRegisteredException;
import io.github.pavelvoid.linktracker.scrapper.exception.ChatNotFoundException;
import io.github.pavelvoid.linktracker.scrapper.exception.LinkAlreadyTrackedException;
import io.github.pavelvoid.linktracker.scrapper.exception.LinkNotFoundException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ChatNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleChatNotFound(ChatNotFoundException ex) {
        return Map.of("message", ex.getMessage());
    }

    @ExceptionHandler(ChatAlreadyRegisteredException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleChatAlreadyRegistered(ChatAlreadyRegisteredException ex) {
        return Map.of("message", ex.getMessage());
    }

    @ExceptionHandler(LinkNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleLinkNotFound(LinkNotFoundException ex) {
        return Map.of("message", ex.getMessage());
    }

    @ExceptionHandler(LinkAlreadyTrackedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleLinkAlreadyTracked(LinkAlreadyTrackedException ex) {
        return Map.of("message", ex.getMessage());
    }
}
