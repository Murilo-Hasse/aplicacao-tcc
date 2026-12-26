package br.edu.utfpr.tcc.pessoa;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cenário 1 (I/O): contrato da Rinha de Backend 2023 Q3. */
@RestController
class PessoaController {

	private final PessoaRepository pessoas;

	PessoaController(PessoaRepository pessoas) {
		this.pessoas = pessoas;
	}

	@PostMapping("/pessoas")
	ResponseEntity<Void> criar(@RequestBody NovaPessoa nova) {
		Pessoa pessoa = nova.validar();
		if (!pessoas.inserir(pessoa)) {
			return ResponseEntity.unprocessableContent().build();
		}
		return ResponseEntity.created(URI.create("/pessoas/" + pessoa.id())).build();
	}

	@GetMapping("/pessoas/{id}")
	ResponseEntity<Pessoa> buscarPorId(@PathVariable UUID id) {
		return ResponseEntity.of(pessoas.buscarPorId(id));
	}

	@GetMapping("/pessoas")
	List<Pessoa> buscarPorTermo(@RequestParam("t") String termo) {
		return pessoas.buscarPorTermo(termo);
	}

	@GetMapping(path = "/contagem-pessoas", produces = "text/plain")
	String contar() {
		return Long.toString(pessoas.contar());
	}
}
