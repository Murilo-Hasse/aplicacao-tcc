package br.edu.utfpr.tcc.pessoa;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PessoaRepository {

	private static final String CAMPOS = "SELECT id, apelido, nome, nascimento, stack FROM pessoas ";

	private final JdbcClient jdbc;

	PessoaRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Devolve false se o apelido já existir. */
	boolean inserir(Pessoa p) {
		String[] stack = p.stack() == null ? null : p.stack().toArray(String[]::new);
		return jdbc.sql("""
				INSERT INTO pessoas (id, apelido, nome, nascimento, stack, busca)
				VALUES (?, ?, ?, ?, ?, ?)
				ON CONFLICT (apelido) DO NOTHING""")
				.params(p.id(), p.apelido(), p.nome(), p.nascimento(), stack, textoDeBusca(p))
				.update() == 1;
	}

	Optional<Pessoa> buscarPorId(UUID id) {
		return jdbc.sql(CAMPOS + "WHERE id = ?").param(id).query(PessoaRepository::mapear).optional();
	}

	List<Pessoa> buscarPorTermo(String termo) {
		String literal = termo.toLowerCase(Locale.ROOT)
				.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
		return jdbc.sql(CAMPOS + "WHERE busca LIKE ? LIMIT 50")
				.param("%" + literal + "%").query(PessoaRepository::mapear).list();
	}

	long contar() {
		return jdbc.sql("SELECT count(*) FROM pessoas").query(Long.class).single();
	}

	private static String textoDeBusca(Pessoa p) {
		Stream<String> itens = p.stack() == null ? Stream.empty() : p.stack().stream();
		return Stream.concat(Stream.of(p.apelido(), p.nome()), itens)
				.collect(Collectors.joining("\n")).toLowerCase(Locale.ROOT);
	}

	private static Pessoa mapear(ResultSet rs, int linha) throws SQLException {
		var stack = rs.getArray("stack");
		return new Pessoa(
				rs.getObject("id", UUID.class),
				rs.getString("apelido"),
				rs.getString("nome"),
				rs.getObject("nascimento", LocalDate.class),
				stack == null ? null : List.of((String[]) stack.getArray()));
	}
}
