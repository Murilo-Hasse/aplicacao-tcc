package br.edu.utfpr.tcc.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Consultas do relatório. O banco só soma; ordenar, agrupar por categoria e acumular fica na
 * aplicação, para que o trabalho pesado do cenário 2 seja da API e não do PostgreSQL.
 */
@Repository
class VendasRepository {

	private final JdbcClient jdbc;

	VendasRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	VendasTrimestre trimestreAte(YearMonth ultimo) {
		List<YearMonth> meses = List.of(ultimo.minusMonths(2), ultimo.minusMonths(1), ultimo);
		LocalDate inicio = meses.getFirst().atDay(1);
		LocalDate fim = ultimo.plusMonths(1).atDay(1);
		return new VendasTrimestre(meses, dias(inicio, fim), produtos(meses, inicio, fim), clientes(inicio, fim));
	}

	private List<VendasTrimestre.Dia> dias(LocalDate inicio, LocalDate fim) {
		return jdbc.sql("""
				SELECT data, count(*) AS vendas, sum(total) AS total
				FROM vendas
				WHERE data >= :inicio AND data < :fim
				GROUP BY data
				ORDER BY data""")
				.param("inicio", inicio).param("fim", fim)
				.query((rs, n) -> new VendasTrimestre.Dia(rs.getObject("data", LocalDate.class),
						rs.getLong("vendas"), rs.getBigDecimal("total")))
				.list();
	}

	private List<VendasTrimestre.Produto> produtos(List<YearMonth> meses, LocalDate inicio, LocalDate fim) {
		// Uma coluna por mês mantém o agrupamento só por produto; agrupar também por mês fazia
		// o PostgreSQL ordenar em disco.
		return jdbc.sql("""
				SELECT p.nome, p.categoria, s.quantidade, s.mes1, s.mes2, s.mes3
				FROM (
				    SELECT i.produto_id,
				           sum(i.quantidade) AS quantidade,
				           sum(i.quantidade * i.preco_unitario) FILTER (WHERE v.data < :mes2) AS mes1,
				           sum(i.quantidade * i.preco_unitario) FILTER (WHERE v.data >= :mes2 AND v.data < :mes3) AS mes2,
				           sum(i.quantidade * i.preco_unitario) FILTER (WHERE v.data >= :mes3) AS mes3
				    FROM vendas v
				    JOIN itens_venda i ON i.venda_id = v.id
				    WHERE v.data >= :inicio AND v.data < :fim
				    GROUP BY i.produto_id
				) s
				JOIN produtos p ON p.id = s.produto_id""")
				.param("inicio", inicio).param("fim", fim)
				.param("mes2", meses.get(1).atDay(1)).param("mes3", meses.get(2).atDay(1))
				.query((rs, n) -> new VendasTrimestre.Produto(rs.getString("nome"), rs.getString("categoria"),
						rs.getLong("quantidade"), List.of(ouZero(rs.getBigDecimal("mes1")),
								ouZero(rs.getBigDecimal("mes2")), ouZero(rs.getBigDecimal("mes3")))))
				.list();
	}

	private List<VendasTrimestre.Cliente> clientes(LocalDate inicio, LocalDate fim) {
		return jdbc.sql("""
				SELECT c.nome, c.cidade, c.uf, s.vendas, s.total
				FROM (
				    SELECT cliente_id, count(*) AS vendas, sum(total) AS total
				    FROM vendas
				    WHERE data >= :inicio AND data < :fim
				    GROUP BY cliente_id
				    ORDER BY total DESC, cliente_id
				    LIMIT 10
				) s
				JOIN clientes c ON c.id = s.cliente_id
				ORDER BY s.total DESC, c.id""")
				.param("inicio", inicio).param("fim", fim)
				.query((rs, n) -> new VendasTrimestre.Cliente(rs.getString("nome"), rs.getString("cidade"),
						rs.getString("uf"), rs.getLong("vendas"), rs.getBigDecimal("total")))
				.list();
	}

	private static BigDecimal ouZero(BigDecimal valor) {
		return valor == null ? BigDecimal.ZERO : valor;
	}
}
