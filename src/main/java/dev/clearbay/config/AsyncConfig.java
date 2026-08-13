package dev.clearbay.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class AsyncConfig {

	@Bean(name = "taskExecutor")
	@Profile("!test")
	public Executor asyncExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(4);
		executor.setMaxPoolSize(8);
		executor.setThreadNamePrefix("clearbay-job-");
		executor.initialize();
		return executor;
	}

	@Bean(name = "taskExecutor")
	@Profile("test")
	public Executor syncExecutor() {
		return new SyncTaskExecutor();
	}
}
