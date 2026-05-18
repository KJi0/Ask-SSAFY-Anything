package com.ssafy.bot;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
public class BotController {

    private final RagClientService ragClientService;

    public BotController(RagClientService ragClientService) {
        this.ragClientService = ragClientService;
    }

    @ResponseBody
    @GetMapping(value = "/ask", produces = MediaType.TEXT_PLAIN_VALUE)
    public String ask(@RequestParam String question, HttpSession session) {
        List<ChatMessage> history = history(session);
        history.add(new ChatMessage("user", question));
        String answer = ragClientService.ask(question);
        history.add(new ChatMessage("model", answer));
        return answer;
    }

    @ResponseBody
    @GetMapping(value = "/clear", produces = MediaType.TEXT_PLAIN_VALUE)
    public String clear(HttpSession session) {
        session.invalidate();
        return "New chat started.";
    }

    @SuppressWarnings("unchecked")
    private List<ChatMessage> history(HttpSession session) {
        Object value = session.getAttribute("history");
        if (value instanceof List<?>) {
            return (List<ChatMessage>) value;
        }
        List<ChatMessage> history = new ArrayList<>();
        session.setAttribute("history", history);
        return history;
    }
}
