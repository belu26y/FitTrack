package com.fittrack.backend.usuarios;

import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class RecuperacionCorreoConfig {
    @Bean
    public ThreadPoolTaskExecutor correoRecuperacionExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("correo-recuperacion-");
        return executor;
    }
}
