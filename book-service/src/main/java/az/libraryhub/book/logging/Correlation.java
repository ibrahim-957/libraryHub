package az.libraryhub.book.logging;

import org.slf4j.MDC;
import org.springframework.amqp.core.Message;

import java.util.UUID;
import java.util.regex.Pattern;

public final class Correlation implements AutoCloseable {
    public static final String HEADER = "X-Correlation-ID";
    private static final String KEY = "correlation_id";
    private static final Pattern ID = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    private final String previous = MDC.get(KEY);

    public Correlation(String incoming) {
        MDC.put(KEY, incoming != null && ID.matcher(incoming).matches()
                ? incoming : UUID.randomUUID().toString());
    }

    public static String current() {
        return MDC.get(KEY);
    }

    public static Message propagate(Message message) {
        if (current() != null) {
            message.getMessageProperties().setHeader(HEADER, current());
        }
        return message;
    }

    @Override
    public void close() {
        if (previous == null) {
            MDC.remove(KEY);
        } else {
            MDC.put(KEY, previous);
        }
    }
}
