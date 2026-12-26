package br.edu.utfpr.tcc;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Garante a premissa central do experimento: a propriedade realmente troca o tipo de thread
 * que atende a requisição. Usa um Tomcat real (MockMvc rodaria na thread do teste) e dispensa
 * o banco, que é verificado no smoke test.
 */
class ModeloDeThreadsTest {

	@TestConfiguration
	@RestController
	static class SondaController {
		@GetMapping("/sonda-thread")
		String thread() {
			return Thread.currentThread().isVirtual() ? "virtual" : "platform";
		}
	}

	static String threadDaRequisicao(int porta) throws Exception {
		try (HttpClient http = HttpClient.newHttpClient()) {
			URI uri = URI.create("http://localhost:" + porta + "/sonda-thread");
			return http.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString()).body();
		}
	}

	@Nested
	@Import(SondaController.class)
	@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
			properties = "spring.threads.virtual.enabled=false")
	class ComPlatformThreads {
		@Test
		void atendeEmThreadDoSistema(@LocalServerPort int porta) throws Exception {
			assertThat(threadDaRequisicao(porta)).isEqualTo("platform");
		}
	}

	@Nested
	@Import(SondaController.class)
	@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
			properties = "spring.threads.virtual.enabled=true")
	class ComVirtualThreads {
		@Test
		void atendeEmThreadVirtual(@LocalServerPort int porta) throws Exception {
			assertThat(threadDaRequisicao(porta)).isEqualTo("virtual");
		}
	}
}
