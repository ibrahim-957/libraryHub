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
        if (!log.isDebugEnabled()) {
            return call.proceed();
        }
        long start = System.nanoTime();
        boolean success = false;
        try {
            Object result = call.proceed();
            success = true;
            return result;
        } finally {
            String operation = call.getSignature().getDeclaringType().getSimpleName() + "." + call.getSignature().getName();
            String outcome = success ? "completed" : "failed";
            log.atDebug().addKeyValue("operation", operation)
                    .addKeyValue("outcome", outcome)
                    .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                    .log("Action.{} {}", operation, outcome);
        }
    }
}
