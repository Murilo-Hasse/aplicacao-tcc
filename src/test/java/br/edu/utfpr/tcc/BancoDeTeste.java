package br.edu.utfpr.tcc;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** PostgreSQL real com os mesmos scripts de infra/db usados na stack, compartilhado entre os testes. */
@TestConfiguration(proxyBeanMethods = false)
public class BancoDeTeste {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgres() {
		return new PostgreSQLContainer("postgres:15.20-alpine")
				.withCopyFileToContainer(MountableFile.forHostPath("infra/db"), "/docker-entrypoint-initdb.d");
	}
}
