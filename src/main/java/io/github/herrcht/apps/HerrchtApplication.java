package io.github.herrcht.apps;

import io.github.herrcht.apps.iam.HerrchtShellRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.modulith.Modulithic;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Arrays;

@Modulithic(systemName = "Herrcht Server")
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
@EnableScheduling
public class HerrchtApplication {

	public static void main(String[] args) {
		if (args.length > 0 && "shell".equalsIgnoreCase(args[0])) {
			String[] shellArgs = Arrays.copyOfRange(args, 1, args.length);
			int exitCode = HerrchtShellRunner.run(HerrchtApplication.class, shellArgs);
			System.exit(exitCode);
			return;
		}

		SpringApplication.run(HerrchtApplication.class, args);
	}
}