package br.edu.utfpr.tcc.pessoa;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Corpo do POST /pessoas. Tipo JSON errado é rejeitado antes, na desserialização (400).
 * O contrato da Rinha não define o status para campo longo demais; aqui é 422.
 */
record NovaPessoa(String apelido, String nome, String nascimento, List<String> stack) {

	Pessoa validar() {
		exigirTexto(apelido, 32);
		exigirTexto(nome, 100);
		if (stack != null) {
			stack.forEach(item -> exigirTexto(item, 32));
		}
		if (nascimento == null) {
			throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT);
		}
		return new Pessoa(UUID.randomUUID(), apelido, nome, data(nascimento), stack);
	}

	private static void exigirTexto(String valor, int maximo) {
		if (valor == null || valor.length() > maximo) {
			throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT);
		}
	}

	private static LocalDate data(String texto) {
		try {
			return LocalDate.parse(texto);
		} catch (DateTimeParseException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
	}
}
