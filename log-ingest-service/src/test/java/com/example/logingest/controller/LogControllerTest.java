package com.example.logingest.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.logingest.model.HttpMethod;
import com.example.logingest.model.LogEvent;
import com.example.logingest.service.LogEventMapper;
import com.example.logingest.service.LogIngestionService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(LogController.class)
class LogControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private LogEventMapper logEventMapper;

    @MockBean
    private LogIngestionService ingestionService;

    @Test
    void shouldReturnAcceptedWhenQueueHasCapacity() throws Exception {
        when(logEventMapper.toLogEvent(any())).thenReturn(
            new LogEvent(LocalDateTime.parse("2026-06-23T10:15:30"), "192.168.1.1", HttpMethod.GET, "/api", 200)
        );
        when(ingestionService.enqueue(any())).thenReturn(true);

        mockMvc.perform(post("/logs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "timestamp": "2026-06-23T10:15:30",
                      "ip": "192.168.1.1",
                      "method": "GET",
                      "path": "/api",
                      "status": 200
                    }
                    """))
            .andExpect(status().isAccepted());
    }

    @Test
    void shouldNotExposeStatsEndpoint() throws Exception {
        mockMvc.perform(get("/stats"))
            .andExpect(status().isNotFound());
    }
}
