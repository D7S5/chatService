package com.example.chatService.service;

import com.example.chatService.component.ChatRateLimiter;
import com.example.chatService.dto.ChatMessageType;
import com.example.chatService.dto.GroupMessageDto;
import com.example.chatService.kafka.GroupMessageProducer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatMessageServiceTest {
    @Mock ChatRateLimiter limiter;
    @Mock SimpMessagingTemplate messaging;
    @Mock GroupMessageProducer producer;
    @Mock ChatMessageValidator validator;
    @InjectMocks ChatMessageService service;

    private final GroupMessageDto message = GroupMessageDto.builder()
            .roomId("room").content("hello").build();

    @Test
    void publishesValidatedMessageWithAuthenticatedSenderAndTimestamp() {
        when(validator.validate(ChatMessageType.TEXT, "hello", null, "alice"))
                .thenReturn(ChatMessageType.TEXT);
        when(limiter.allowUser("alice")).thenReturn(true);
        when(limiter.allowRoom("room")).thenReturn(true);
        when(limiter.allowOrBan("alice")).thenReturn(true);

        service.send(message, "alice");

        assertThat(message.getSenderId()).isEqualTo("alice");
        assertThat(message.getMessageType()).isEqualTo(ChatMessageType.TEXT);
        assertThat(message.getSentAt()).isPositive();
        verify(producer).send(message);
    }

    @Test
    void dropsMessageWhenRoomRateLimitIsExceeded() {
        when(limiter.allowUser("alice")).thenReturn(true);
        when(limiter.allowRoom("room")).thenReturn(false);

        service.send(message, "alice");

        verifyNoInteractions(producer, messaging);
    }

    @Test
    void notifiesBannedSenderWithRetryDelayAndDoesNotPublish() {
        when(limiter.allowUser("alice")).thenReturn(true);
        when(limiter.allowRoom("room")).thenReturn(true);
        when(limiter.getBanTtl("alice")).thenReturn(15L);

        service.send(message, "alice");

        verify(messaging).convertAndSendToUser(
                "alice", "/queue/rate-limit", Map.of("type", "CHAT_BANNED", "retryAfter", 15L));
        verifyNoInteractions(producer);
    }
}
