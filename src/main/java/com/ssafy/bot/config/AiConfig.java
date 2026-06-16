package com.ssafy.bot.config;

import com.ssafy.bot.service.GmsGeminiChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /**
     * ChatModel 구현은 GmsGeminiChatModel(SSAFY GMS 프록시 직접 호출)을 사용한다.
     * 시스템 프롬프트는 요청마다 RAG 단계별로 달라지므로 BotService에서 직접 지정한다.
     */
    @Bean
    public ChatClient chatClient(GmsGeminiChatModel chatModel) {
        return ChatClient.builder(chatModel).build();
    }
}