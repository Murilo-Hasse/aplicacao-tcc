package br.edu.utfpr.tcc.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Dados do relatório: três meses consecutivos, do mais antigo para o mais recente. */
record VendasTrimestre(List<YearMonth> meses, List<Dia> dias, List<Produto> produtos, List<Cliente> clientes) {

	record Dia(LocalDate data, long vendas, BigDecimal total) {
	}

	/** {@code porMes} segue a ordem de {@link VendasTrimestre#meses()}. */
	record Produto(String nome, String categoria, long quantidade, List<BigDecimal> porMes) {
		BigDecimal total() {
			return porMes.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
		}
	}

	record Cliente(String nome, String cidade, String uf, long vendas, BigDecimal total) {
	}
}
