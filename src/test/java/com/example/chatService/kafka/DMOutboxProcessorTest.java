package com.example.chatService.kafka;

import com.example.chatService.dto.ChatMessageType;
import com.example.chatService.dto.DMMessageKafkaDto;
import com.example.chatService.dto.MessagingStatus;
import com.example.chatService.entity.DMOutbox;
import com.example.chatService.repository.DMOutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DMOutboxProcessorTest {
    @Mock DMOutboxRepository repository;
    @Mock KafkaTemplate<String, DMMessageKafkaDto> kafka;
    @InjectMocks DMOutboxProcessor processor;

    private final DMOutbox entry = DMOutbox.builder()
            .roomId("room")
            .senderId("alice")
            .senderName("Alice")
            .content("hello")
            .messageType(ChatMessageType.TEXT)
            .eventTimestamp(1234)
            .status(MessagingStatus.PROCESSING)
            .lockedBy("worker")
            .lockedAt(OffsetDateTime.parse("2026-01-01T00:00:00Z"))
            .build();

    @BeforeEach
    void setWorkerId() {
        ReflectionTestUtils.setField(processor, "workerId", "worker");
    }

    @Test
    void sendsTheStoredPayloadAndReleasesTheClaimAfterAcknowledgement() throws Exception {
        claimEntry();
        when(kafka.send(eq("dm-messages"), eq("room"), any(DMMessageKafkaDto.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        processor.processOutbox();

        ArgumentCaptor<DMMessageKafkaDto> message = ArgumentCaptor.forClass(DMMessageKafkaDto.class);
        verify(kafka).send(eq("dm-messages"), eq("room"), message.capture());
        assertThat(message.getValue())
                .extracting(DMMessageKafkaDto::getRoomId, DMMessageKafkaDto::getSenderId,
                        DMMessageKafkaDto::getSenderName, DMMessageKafkaDto::getContent,
                        DMMessageKafkaDto::getMessageType, DMMessageKafkaDto::getSentAt)
                .containsExactly("room", "alice", "Alice", "hello", ChatMessageType.TEXT, 1234L);
        assertThat(entry.getStatus()).isEqualTo(MessagingStatus.SENT);
        assertThat(entry.getLockedBy()).isNull();
        assertThat(entry.getLockedAt()).isNull();
    }

    @Test
    void failedKafkaAcknowledgementReturnsEntryToRetryableState() throws Exception {
        claimEntry();
        when(kafka.send(eq("dm-messages"), eq("room"), any(DMMessageKafkaDto.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));

        processor.processOutbox();

        assertThat(entry.getStatus()).isEqualTo(MessagingStatus.NEW);
        assertThat(entry.getLockedBy()).isNull();
        assertThat(entry.getLockedAt()).isNull();
    }

    @Test
    void skipsKafkaWhenNoEntriesAreClaimed() throws Exception {
        processor.processOutbox();

        verify(repository).claimBatch("worker", 100);
        verifyNoInteractions(kafka);
    }

    private void claimEntry() {
        when(repository.claimBatch("worker", 100)).thenReturn(1);
        when(repository.findByStatusAndLockedByOrderByIdAsc(MessagingStatus.PROCESSING, "worker"))
                .thenReturn(List.of(entry));
    }
}
