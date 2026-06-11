package com.jiang.controller;

import com.jiang.repository.ChatHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import static org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor.CHAT_MEMORY_CONVERSATION_ID_KEY;

@Slf4j
@RestController
@RequestMapping("/ai")
public class GameController {

    private final ChatClient gameChatClient;
    private final ChatHistoryRepository chatHistoryRepository;
    
    public GameController(@Qualifier("gameChatClient") ChatClient gameChatClient, 
                         ChatHistoryRepository chatHistoryRepository) {
        this.gameChatClient = gameChatClient;
        this.chatHistoryRepository = chatHistoryRepository;
    }

    @RequestMapping(value="/game", produces = "text/html;charset=utf-8")
    public Flux<String> chat(String prompt, String chatId) {
        log.info("Received game request: chatId={}, prompt={}", chatId, prompt);
        chatHistoryRepository.save("game", chatId);
        
        return gameChatClient.prompt()
                .user(prompt)
                .advisors(a -> a.param(CHAT_MEMORY_CONVERSATION_ID_KEY, chatId))
                .stream()
                .content();
    }
}
