package ru.highload.gateway.api.rest;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.highload.gateway.api.dto.AcceptWebhookResponse;
import ru.highload.gateway.application.model.AcceptedWebhook;
import ru.highload.gateway.application.usecase.AcceptWebhookUseCase;

import java.util.Collections;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

    private final AcceptWebhookUseCase acceptWebhookUseCase;

    public WebhookController(AcceptWebhookUseCase acceptWebhookUseCase) {
        this.acceptWebhookUseCase = acceptWebhookUseCase;
    }

    @PostMapping("/{sourceKey}")
    public ResponseEntity<AcceptWebhookResponse> accept(
            @PathVariable String sourceKey,
            @RequestBody String body,
            HttpServletRequest request
    ) {
        Map<String, String> headers = headers(request);
        headers.putIfAbsent("x-correlation-id", java.util.UUID.randomUUID().toString());
        AcceptedWebhook accepted = acceptWebhookUseCase.accept(sourceKey, body, headers);
        AcceptWebhookResponse response = new AcceptWebhookResponse(
                accepted.eventId(),
                accepted.correlationId(),
                "ACCEPTED",
                accepted.duplicate()
        );
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .header("X-Correlation-ID", accepted.correlationId())
                .body(response);
    }

    private Map<String, String> headers(HttpServletRequest request) {
        return Collections.list(request.getHeaderNames())
                .stream()
                .collect(Collectors.toMap(
                        String::toLowerCase,
                        request::getHeader,
                        (left, right) -> left
                ));
    }
}
