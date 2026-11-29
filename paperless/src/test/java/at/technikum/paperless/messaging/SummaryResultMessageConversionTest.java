package at.technikum.paperless.messaging;

import at.technikum.paperless.config.RabbitMQConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SummaryResultMessageConversionTest {

    @Test
    void convertsGenaiSummaryResultEventJson() {
        // JSON as published by the GenAI worker on queue "genai.results"
        String json = """
                {"documentId":"7","summary":"Eine Rechnung mit der Nummer 123."}""";

        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        // Spring AMQP adds a __TypeId__ header pointing at the producer's class.
        props.setHeader("__TypeId__", "at.technikum.genaiworker.messaging.SummaryResultEvent");

        Message message = new Message(json.getBytes(StandardCharsets.UTF_8), props);

        JacksonJsonMessageConverter converter = (JacksonJsonMessageConverter) new RabbitMQConfig().messageConverter();

        SummaryResultEvent event = (SummaryResultEvent) converter.fromMessage(message, SummaryResultEvent.class);

        assertEquals("7", event.documentId());
        assertEquals("Eine Rechnung mit der Nummer 123.", event.summary());
    }
}

