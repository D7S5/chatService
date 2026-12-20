package com.example.chatService.controller;

import com.example.chatService.exception.GlobalExceptionHandler;
import com.example.chatService.service.ImageStorageService;
import org.junit.jupiter.api.Test;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatImageControllerTest {
    @Test
    void missingMultipartImageReturnsBadRequestWithoutInvokingStorage() throws Exception {
        ImageStorageService storage = mock(ImageStorageService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatImageController(storage))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(multipart("/api/chat/images"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("image 파일이 필요합니다."));

        verifyNoInteractions(storage);
    }
}
