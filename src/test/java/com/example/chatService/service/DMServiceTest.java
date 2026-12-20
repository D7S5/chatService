package com.example.chatService.service;

import com.example.chatService.dto.DMRoomDto;
import com.example.chatService.entity.DMRoom;
import com.example.chatService.entity.User;
import com.example.chatService.repository.DMMessageRepository;
import com.example.chatService.repository.DMRoomRepository;
import com.example.chatService.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DMServiceTest {
    @Mock DMRoomRepository rooms;
    @Mock DMMessageRepository messages;
    @Mock UserRepository users;
    @InjectMocks DMService service;

    private final DMRoom room = DMRoom.builder()
            .roomId("room").userAId("alice").userBId("bob").build();

    @Test
    void reusesExistingRoomWhenParticipantOrderIsReversed() {
        when(rooms.findByUserBIdAndUserAId("bob", "alice")).thenReturn(Optional.of(room));

        assertThat(service.startOrGetRoom("bob", "alice")).isSameAs(room);
        verify(rooms, never()).save(any());
    }

    @Test
    void createsRoomWhenThePairHasNoExistingRoom() {
        when(rooms.save(any(DMRoom.class))).thenAnswer(call -> call.getArgument(0));

        DMRoom created = service.startOrGetRoom("alice", "bob");

        assertThat(created.getRoomId()).isNotBlank();
        assertThat(created.getUserAId()).isEqualTo("alice");
        assertThat(created.getUserBId()).isEqualTo("bob");
        verify(rooms).save(created);
    }

    @Test
    void listsTheOtherParticipantAndUnreadCountForTheRequestingUser() {
        User alice = User.builder().id("alice").username("Alice").build();
        when(rooms.findByUser("bob")).thenReturn(List.of(room));
        when(users.findById("alice")).thenReturn(Optional.of(alice));
        when(messages.countUnread("room", "bob")).thenReturn(3);

        assertThat(service.getUserRoomsWithUnread("bob"))
                .containsExactly(new DMRoomDto("room", "alice", "Alice", 3));
    }

    @Test
    void doesNotQueryMessagesForAMissingRoom() {
        assertThatThrownBy(() -> service.getMessages("missing"))
                .hasMessage("Room not found");
        verifyNoInteractions(messages);
    }
}
