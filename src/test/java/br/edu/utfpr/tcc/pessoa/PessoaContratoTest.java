package br.edu.utfpr.tcc.pessoa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** Contrato da Rinha 2023 Q3 contra um PostgreSQL real, com o mesmo SQL usado na stack. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest
class PessoaContratoTest {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:15.20-alpine")
			.withCopyFileToContainer(MountableFile.forHostPath("infra/db/01-pessoas.sql"),
					"/docker-entrypoint-initdb.d/01-pessoas.sql");

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@BeforeEach
	void limpar() {
		jdbc.sql("TRUNCATE pessoas").update();
	}

	ResultActions criar(String json) throws Exception {
		return mvc.perform(post("/pessoas").contentType(MediaType.APPLICATION_JSON).content(json));
	}

	static String pessoa(String apelido, String nome, String nascimento, String stack) {
		return "{\"apelido\":%s,\"nome\":%s,\"nascimento\":%s,\"stack\":%s}".formatted(apelido, nome, nascimento, stack);
	}

	@Test
	void criaEConsultaPeloLocation() throws Exception {
		String location = criar(pessoa("'josé'", "'José Roberto'", "'2000-10-01'", "['C#','Node']").replace('\'', '"'))
				.andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");

		assertThat(location).startsWith("/pessoas/");
		mvc.perform(get(location)).andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(location.substring("/pessoas/".length())))
				.andExpect(jsonPath("$.apelido").value("josé"))
				.andExpect(jsonPath("$.nome").value("José Roberto"))
				.andExpect(jsonPath("$.nascimento").value("2000-10-01"))
				.andExpect(jsonPath("$.stack[1]").value("Node"));
	}

	@ParameterizedTest(name = "{0} -> {5}")
	@CsvSource(delimiter = ';', quoteCharacter = '`', textBlock = """
			stack nula          ; "a"  ; "n"  ; "1985-09-23" ; null         ; 201
			stack vazia         ; "a"  ; "n"  ; "1985-09-23" ; []           ; 201
			apelido nulo        ; null ; "n"  ; "1985-09-23" ; null         ; 422
			nome nulo           ; "a"  ; null ; "1985-09-23" ; null         ; 422
			nascimento nulo     ; "a"  ; "n"  ; null         ; null         ; 422
			item nulo na stack  ; "a"  ; "n"  ; "1985-09-23" ; [null]       ; 422
			nome numérico       ; "a"  ; 1    ; "1985-09-23" ; null         ; 400
			nome booleano       ; "a"  ; true ; "1985-09-23" ; null         ; 400
			item numérico       ; "a"  ; "n"  ; "1985-09-23" ; [1, "PHP"]   ; 400
			stack em texto      ; "a"  ; "n"  ; "1985-09-23" ; "string"     ; 400
			data em texto       ; "a"  ; "n"  ; "null"       ; null         ; 400
			data inexistente    ; "a"  ; "n"  ; "1940-13-14" ; null         ; 400
			json quebrado       ; "a"  ; "n"  ; "1985-09-23" ; [            ; 400
			""")
	void validaOCorpo(String caso, String apelido, String nome, String nascimento, String stack, int esperado)
			throws Exception {
		criar(pessoa(apelido, nome, nascimento, stack)).andExpect(status().is(esperado));
	}

	@Test
	void limitaOTamanhoDosCampos() throws Exception {
		criar(pessoa("\"" + "a".repeat(32) + "\"", "\"" + "n".repeat(100) + "\"", "\"2000-01-01\"",
				"[\"" + "s".repeat(32) + "\"]")).andExpect(status().isCreated());
		criar(pessoa("\"" + "a".repeat(33) + "\"", "\"n\"", "\"2000-01-01\"", "null")).andExpect(status().is(422));
		criar(pessoa("\"b\"", "\"" + "n".repeat(101) + "\"", "\"2000-01-01\"", "null")).andExpect(status().is(422));
		criar(pessoa("\"b\"", "\"n\"", "\"2000-01-01\"", "[\"" + "s".repeat(33) + "\"]")).andExpect(status().is(422));
	}

	@Test
	void recusaApelidoRepetido() throws Exception {
		String json = pessoa("\"ana\"", "\"Ana\"", "\"1985-09-23\"", "null");
		criar(json).andExpect(status().isCreated());
		criar(json).andExpect(status().is(422));
		mvc.perform(get("/contagem-pessoas")).andExpect(status().isOk()).andExpect(content().string("1"));
	}

	@Test
	void buscaPorTrechoSemDiferenciarMaiusculas() throws Exception {
		criar(pessoa("\"zé_100%\"", "\"José Roberto\"", "\"2000-10-01\"", "[\"Node\"]"));
		criar(pessoa("\"ana\"", "\"Ana Barbosa\"", "\"1985-09-23\"", "null"));

		for (String termo : new String[] {"BERTO", "node", "zé_", "0%"}) {
			mvc.perform(get("/pessoas").param("t", termo)).andExpect(status().isOk())
					.andExpect(jsonPath("$.length()").value(1))
					.andExpect(jsonPath("$[0].nome").value("José Roberto"));
		}
		mvc.perform(get("/pessoas").param("t", "python")).andExpect(status().isOk()).andExpect(content().json("[]"));
	}

	@Test
	void buscaDevolveNoMaximo50() throws Exception {
		for (int i = 0; i < 51; i++) {
			criar(pessoa("\"p" + i + "\"", "\"Igual\"", "\"2000-01-01\"", "null"));
		}
		mvc.perform(get("/pessoas").param("t", "igual")).andExpect(jsonPath("$.length()").value(50));
	}

	@Test
	void statusDasConsultasInvalidas() throws Exception {
		mvc.perform(get("/pessoas")).andExpect(status().isBadRequest());
		mvc.perform(get("/pessoas/" + UUID.randomUUID())).andExpect(status().isNotFound());
	}
}
