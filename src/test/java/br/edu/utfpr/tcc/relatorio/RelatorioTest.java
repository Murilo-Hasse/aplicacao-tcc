package br.edu.utfpr.tcc.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.utfpr.tcc.BancoDeTeste;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@SpringBootTest
@Import(BancoDeTeste.class)
class RelatorioTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Test
	void pdfTrazOsTresMesesComOsValoresDoBanco() throws Exception {
		byte[] pdf = mvc.perform(get("/relatorio-pdf").param("mes", "2025-12"))
				.andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF))
				.andReturn().getResponse().getContentAsByteArray();
		Files.write(Path.of("build/relatorio.pdf"), pdf);   // para conferir a aparência

		PdfReader leitor = new PdfReader(pdf);
		PdfTextExtractor extrator = new PdfTextExtractor(leitor);
		StringBuilder paginas = new StringBuilder();
		for (int i = 1; i <= leitor.getNumberOfPages(); i++) {
			paginas.append(extrator.getTextFromPage(i));
		}
		String texto = semEspacos(paginas.toString());

		assertThat(texto).contains("outubrode2025", "novembrode2025", "dezembrode2025");
		for (String mes : new String[] {"2025-10", "2025-11", "2025-12"}) {
			// Somado pelos itens, e não por vendas.total: confere também a coerência da base.
			assertThat(texto).contains(dinheiro("""
					SELECT sum(i.quantidade * i.preco_unitario) FROM vendas v JOIN itens_venda i ON i.venda_id = v.id
					WHERE to_char(v.data, 'YYYY-MM') = '%s'""".formatted(mes)));
		}
		assertThat(texto).contains(dinheiro("""
				SELECT sum(i.quantidade * i.preco_unitario) AS t FROM vendas v JOIN itens_venda i ON i.venda_id = v.id
				WHERE v.data >= '2025-10-01' GROUP BY i.produto_id ORDER BY t DESC LIMIT 1"""));
		assertThat(texto).contains(dinheiro("""
				SELECT sum(i.quantidade * i.preco_unitario) FROM vendas v JOIN itens_venda i ON i.venda_id = v.id
				JOIN produtos p ON p.id = i.produto_id
				WHERE v.data >= '2025-10-01' AND p.categoria = 'Tintas'"""));
		assertThat(texto).contains(dinheiro("""
				SELECT sum(total) AS t FROM vendas WHERE data >= '2025-10-01'
				GROUP BY cliente_id ORDER BY t DESC LIMIT 1"""));
	}

	@Test
	void mesInvalidoOuSemVendas() throws Exception {
		mvc.perform(get("/relatorio-pdf")).andExpect(status().isBadRequest());
		mvc.perform(get("/relatorio-pdf").param("mes", "dezembro")).andExpect(status().isBadRequest());
		mvc.perform(get("/relatorio-pdf").param("mes", "2030-01")).andExpect(status().isNotFound());
	}

	private String dinheiro(String sql) {
		BigDecimal valor = jdbc.sql(sql).query(BigDecimal.class).single();
		return semEspacos(NumberFormat.getCurrencyInstance(RelatorioPdf.PT_BR).format(valor));
	}

	private static String semEspacos(String texto) {
		return texto.replaceAll("[\\s\\u00a0]+", "");
	}
}
