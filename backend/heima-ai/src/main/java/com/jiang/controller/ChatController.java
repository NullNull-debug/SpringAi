package com.jiang.controller;

import com.jiang.repository.ChatHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.Media;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.ByteArrayResource;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Objects;

import static org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor.CHAT_MEMORY_CONVERSATION_ID_KEY;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/ai")
public class ChatController {

    @Qualifier("chatClient")
    private final ChatClient chatClient;
    
    private final ChatHistoryRepository chatHistoryRepository;

    @RequestMapping(value="/chat", produces = "text/html;charset=utf-8")
    public Flux<String> chat(String prompt, String chatId) {
        log.info("Received chat request: chatId={}, prompt={}", chatId, prompt);
        chatHistoryRepository.save("chat", chatId);
        return chatClient.prompt()
                .user(prompt)
                .advisors(a -> a.param(CHAT_MEMORY_CONVERSATION_ID_KEY, chatId))
                .stream()
                .content();
    }

    @RequestMapping(value="/chat/file", produces = "text/html;charset=utf-8")
    public Flux<String> chat(String prompt, String chatId, @RequestParam("files") MultipartFile[] files) {
        log.info("Received chat request with files: chatId={}, prompt={}, fileCount={}", 
                chatId, prompt, files != null ? files.length : 0);
        chatHistoryRepository.save("chat", chatId);
        final List<Media> mediaList;
        
        if (files != null && files.length > 0) {
            mediaList = java.util.Arrays.stream(files)
                    .filter(file -> !file.isEmpty())
                    .map(file -> {
                        try {
                            String contentType = file.getContentType();
                            org.springframework.util.MimeType mimeType = 
                                    MimeTypeUtils.parseMimeType(contentType);
                            ByteArrayResource resource = new ByteArrayResource(file.getBytes());
                            return new Media(mimeType, resource);
                        } catch (Exception e) {
                            log.error("Failed to process file: {}", file.getOriginalFilename(), e);
                            return null;
                        }
                    })
                    .filter(Objects::nonNull)
                    .toList();
        } else {
            mediaList = List.of();
        }
        
        return chatClient.prompt()
                .user(u -> {
                    u.text(prompt);
                    if (mediaList != null && !mediaList.isEmpty()) {
                        for (Media media : mediaList) {
                            u.media(media);
                        }
                    }
                })
                .advisors(a -> a.param(CHAT_MEMORY_CONVERSATION_ID_KEY, chatId))
                .stream()
                .content();
    }
}
