package com.jiang.controller;

import com.jiang.repository.ChatHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import static org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor.CHAT_MEMORY_CONVERSATION_ID_KEY;


@RequiredArgsConstructor
@RestController
@RequestMapping("/ai")
public class CustomerServiceController {
    private final ChatClient ServiceChatClient;

    private final ChatHistoryRepository chatHistoryRepository;

    @RequestMapping(value="/service",produces = "text/event-stream;charset=utf-8")
    public String service(String prompt, String chatId) {
        //1、保存会话id
        chatHistoryRepository.save("service",chatId);

        //2、请求模型并返回流式响应
        return ServiceChatClient.prompt()
                .user(prompt)
                .advisors(a -> a.param(CHAT_MEMORY_CONVERSATION_ID_KEY,chatId))
                .call()
                .content();// 直接返回内容，不添加额外前缀
    }

}
