package br.edu.utfpr.tcc.infra;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint de validação da infraestrutura, usado pelo smoke test: mostra qual instância
 * respondeu, em que tipo de thread a requisição rodou de fato e se o banco está acessível.
 */
@RestController
class InfraController {

	record EstadoInfra(String instancia, boolean virtual, boolean banco) {
	}

	private final JdbcClient jdbc;
	private final String instancia;

	InfraController(JdbcClient jdbc, @Value("${tcc.instancia}") String instancia) {
		this.jdbc = jdbc;
		this.instancia = instancia;
	}

	@GetMapping("/infra")
	EstadoInfra estado() {
		int um = jdbc.sql("SELECT 1").query(Integer.class).single();
		return new EstadoInfra(instancia, Thread.currentThread().isVirtual(), um == 1);
	}
}
