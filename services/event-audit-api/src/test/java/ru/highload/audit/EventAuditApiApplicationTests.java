package ru.highload.audit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import ru.highload.audit.infrastructure.persistence.RoutingRuleRepository;
import ru.highload.audit.infrastructure.persistence.WebhookEventRepository;
import ru.highload.audit.infrastructure.persistence.WebhookSourceRepository;

@SpringBootTest
@ActiveProfiles("test")
class EventAuditApiApplicationTests {

    @MockitoBean
    private WebhookSourceRepository webhookSourceRepository;

    @MockitoBean
    private RoutingRuleRepository routingRuleRepository;

    @MockitoBean
    private WebhookEventRepository webhookEventRepository;

    @Test
    void contextLoads() {
    }
}
