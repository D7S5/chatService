package com.example.chatService.service;

import com.example.chatService.dto.RoomRole;
import com.example.chatService.dto.RoomType;
import com.example.chatService.entity.ChatRoom;
import com.example.chatService.repository.ChatRoomV2Repository;
import com.example.chatService.repository.RoomParticipantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoomInviteServiceTest {
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> values;
    @Mock ChatRoomV2Repository rooms;
    @Mock RoomParticipantService participants;
    @Mock RoomParticipantRepository participantRepository;
    @InjectMocks RoomInviteService service;

    @Test
    void ownerOrAdminCanGenerateInviteThatExpiresAfterTenMinutes() {
        ChatRoom room = ChatRoom.create("Private", RoomType.PRIVATE, 4, "owner");
        String roomId = room.getRoomId();
        when(participantRepository.existsByRoomIdAndUserIdAndRoleIn(
                roomId, "owner", List.of(RoomRole.OWNER, RoomRole.ADMIN))).thenReturn(true);
        when(rooms.findById(roomId)).thenReturn(Optional.of(room));
        when(redis.opsForValue()).thenReturn(values);

        String code = service.generateInviteCode(roomId, "owner");

        assertThat(code).isNotBlank();
        verify(values).set("room:invite:" + code, roomId, Duration.ofMinutes(10));
    }

    @Test
    void rejectsInviteGenerationWithoutRoomPrivileges() {
        assertThatThrownBy(() -> service.generateInviteCode("room", "member"))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(rooms, redis);
    }

    @Test
    void validInviteJoinsPrivateRoom() {
        ChatRoom room = ChatRoom.create("Private", RoomType.PRIVATE, 4, "owner");
        String roomId = room.getRoomId();
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("room:invite:code")).thenReturn(roomId);
        when(rooms.findById(roomId)).thenReturn(Optional.of(room));

        assertThat(service.joinByInvite("code", "guest").getRoomId()).isEqualTo(roomId);
        verify(participants).joinRoom(roomId, "guest");
    }

    @Test
    void missingInviteReturnsGoneWhenResolvingRoom() {
        when(redis.opsForValue()).thenReturn(values);

        assertThatThrownBy(() -> service.enterByInvite("expired"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.GONE));
        verifyNoInteractions(rooms, participants);
    }
}
