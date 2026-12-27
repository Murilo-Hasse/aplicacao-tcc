package br.edu.utfpr.tcc.relatorio;

import java.time.YearMonth;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cenário 2 (híbrido): agregação em SQL seguida de geração síncrona de PDF em memória. */
@RestController
class RelatorioController {

	private final VendasRepository repositorio;

	RelatorioController(VendasRepository repositorio) {
		this.repositorio = repositorio;
	}

	/** Compara o mês informado (AAAA-MM) com os dois anteriores. */
	@GetMapping("/relatorio-pdf")
	ResponseEntity<byte[]> relatorio(@RequestParam YearMonth mes) {
		VendasTrimestre vendas = repositorio.trimestreAte(mes);
		if (vendas.dias().isEmpty()) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(RelatorioPdf.gerar(vendas));
	}
}
