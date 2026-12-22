package com.example;

import com.example.service.IndexTranslateService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.io.ByteArrayOutputStream;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EventTranslationTransportTest {
    @Test void detectsLanguagePerFieldAndTargetsEnglishWithoutPublicCache() throws Exception {
        IndexTranslateService translator = new IndexTranslateService();
        HttpClient client=mock(HttpClient.class);
        @SuppressWarnings("unchecked") HttpResponse<String> response=mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(new ObjectMapper().writeValueAsString(Map.of("choices",
                java.util.List.of(Map.of("message",Map.of("content","{\"text1\":\"Construction meeting\",\"text2\":\"Pearl Road\"}"))))));
        when(client.send(any(HttpRequest.class),any(HttpResponse.BodyHandler.class))).thenReturn(response);
        ReflectionTestUtils.setField(translator,"http",client);
        ReflectionTestUtils.setField(translator,"enabled",true);
        ReflectionTestUtils.setField(translator,"apiUrl","https://example.invalid/v1/chat/completions");
        assertEquals(Map.of("text1","Construction meeting","text2","Pearl Road"),
                translator.translateEvent(Map.of("text1","施工咨询会","text2","Jalan Mutiara"),"en"));
        ArgumentCaptor<HttpRequest> captured=ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(captured.capture(),any(HttpResponse.BodyHandler.class));
        CompletableFuture<String> content=new CompletableFuture<>();
        captured.getValue().bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            final ByteArrayOutputStream out=new ByteArrayOutputStream();
            public void onSubscribe(Flow.Subscription subscription){subscription.request(Long.MAX_VALUE);}
            public void onNext(ByteBuffer buffer){byte[] b=new byte[buffer.remaining()]; buffer.get(b); out.writeBytes(b);}
            public void onError(Throwable t){content.completeExceptionally(t);}
            public void onComplete(){content.complete(out.toString(StandardCharsets.UTF_8));}
        });
        String prompt=new ObjectMapper().readTree(content.get(3,TimeUnit.SECONDS)).path("messages").path(0).path("content").asText();
        assertTrue(prompt.contains("EACH string value independently"));
        assertTrue(prompt.contains("English (en)"));
        assertTrue(prompt.contains("施工咨询会"));
        assertTrue(prompt.contains("Jalan Mutiara"));
    }
}
