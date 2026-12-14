package az.libraryhub.user.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Aspect
@Component
public class LoggingAspect {
    @Around("execution(public * az.libraryhub.user.service..*(..))")
    public Object measure(ProceedingJoinPoint call) throws Throwable {
        long start = System.nanoTime();
        boolean success = false;
        try {
            Object result = call.proceed();
            success = true;
            return result;
        } finally {
            var event = success ? log.atInfo() : log.atWarn();
            event.addKeyValue("operation", call.getSignature().toShortString())
                    .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                    .log(success ? "Service call completed" : "Service call failed");
        }
    }
}
