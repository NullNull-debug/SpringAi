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
public class CustomerServiceController {

    private final ChatClient serviceChatClient;
    private final ChatHistoryRepository chatHistoryRepository;
    
    public CustomerServiceController(@Qualifier("serviceChatClientStream") ChatClient serviceChatClient, 
                                    ChatHistoryRepository chatHistoryRepository) {
        this.serviceChatClient = serviceChatClient;
        this.chatHistoryRepository = chatHistoryRepository;
    }

    @CrossOrigin(origins = "*")
    @RequestMapping(value="/service", method = {RequestMethod.GET, RequestMethod.POST}, produces = "text/event-stream;charset=utf-8")
    public Flux<String> chat(String prompt, String chatId) {
        log.info("Received customer service request: chatId={}, prompt={}", chatId, prompt);
        chatHistoryRepository.save("service", chatId);
        
        return serviceChatClient.prompt()
                .user(prompt)
                .advisors(a -> a.param(CHAT_MEMORY_CONVERSATION_ID_KEY, chatId))
                .stream()
                .content()
                .doOnError(error -> log.error("Stream error for chatId={}: {}", chatId, error.getMessage(), error));
    }
}
