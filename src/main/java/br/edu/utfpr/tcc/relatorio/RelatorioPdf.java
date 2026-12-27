package br.edu.utfpr.tcc.relatorio;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.jfree.chart.JFreeChart;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfTemplate;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Monta o PDF em memória. É a parte de CPU do cenário 2: roda depois que a conexão com o banco
 * já voltou ao pool e não faz nenhuma operação bloqueante. Uma instância por relatório.
 */
final class RelatorioPdf {

	static final Locale PT_BR = Locale.of("pt", "BR");

	private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", PT_BR);
	private static final DateTimeFormatter MES_CURTO = DateTimeFormatter.ofPattern("MMM/yyyy", PT_BR);
	private static final Color CINZA = new Color(0x666666);
	private static final Color LINHA = new Color(0xe0e0e0);
	private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
	private static final Font SECAO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
	private static final Font TEXTO = FontFactory.getFont(FontFactory.HELVETICA, 9);
	private static final Font NEGRITO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
	private static final Font DISCRETO = FontFactory.getFont(FontFactory.HELVETICA, 9, CINZA);

	private final NumberFormat moeda = NumberFormat.getCurrencyInstance(PT_BR);
	private final NumberFormat inteiro = NumberFormat.getIntegerInstance(PT_BR);
	private final NumberFormat percentual = NumberFormat.getPercentInstance(PT_BR);
	private final VendasTrimestre vendas;

	private RelatorioPdf(VendasTrimestre vendas) {
		this.vendas = vendas;
		percentual.setMinimumFractionDigits(1);
	}

	static byte[] gerar(VendasTrimestre vendas) {
		return new RelatorioPdf(vendas).montar();
	}

	private byte[] montar() {
		ByteArrayOutputStream saida = new ByteArrayOutputStream(32 * 1024);
		Document pdf = new Document(PageSize.A4, 40, 40, 40, 40);
		PdfWriter escritor = PdfWriter.getInstance(pdf, saida);
		pdf.open();

		pdf.add(new Paragraph("Relatório de vendas", TITULO));
		pdf.add(new Paragraph("%s a %s".formatted(vendas.meses().getFirst().format(MES),
				vendas.meses().getLast().format(MES)), DISCRETO));

		secao(pdf, "Comparativo dos três meses");
		pdf.add(comparativo());
		secao(pdf, "Faturamento acumulado no mês");
		pdf.add(imagem(escritor, GraficosVendas.acumuladoPorDia(vendas), pdf));
		secao(pdf, "Faturamento por categoria");
		pdf.add(imagem(escritor, GraficosVendas.porCategoria(vendas, categorias()), pdf));

		pdf.newPage();
		secao(pdf, "10 clientes com maior faturamento");
		pdf.add(clientes());
		secao(pdf, "Faturamento por produto");
		pdf.add(produtos());

		pdf.close();
		return saida.toByteArray();
	}

	private PdfPTable comparativo() {
		PdfPTable tabela = tabela(1, new float[] {3, 2, 3, 3, 2}, "Mês", "Vendas", "Faturamento", "Ticket médio", "Variação");
		BigDecimal anterior = null;
		for (YearMonth mes : vendas.meses()) {
			long quantidade = 0;
			BigDecimal total = BigDecimal.ZERO;
			for (VendasTrimestre.Dia dia : vendas.dias()) {
				if (YearMonth.from(dia.data()).equals(mes)) {
					quantidade += dia.vendas();
					total = total.add(dia.total());
				}
			}
			linha(tabela, 1, mes.format(MES), inteiro.format(quantidade), moeda.format(total),
					quantidade == 0 ? "-" : moeda.format(total.divide(BigDecimal.valueOf(quantidade), 2, RoundingMode.HALF_UP)),
					anterior == null || anterior.signum() == 0 ? "-"
							: percentual.format(total.subtract(anterior).divide(anterior, 4, RoundingMode.HALF_UP)));
			anterior = total;
		}
		return tabela;
	}

	private Map<String, List<BigDecimal>> categorias() {
		Map<String, List<BigDecimal>> soma = new TreeMap<>();
		for (VendasTrimestre.Produto produto : vendas.produtos()) {
			soma.merge(produto.categoria(), produto.porMes(), (a, b) -> {
				List<BigDecimal> juntos = new ArrayList<>(a.size());
				for (int i = 0; i < a.size(); i++) {
					juntos.add(a.get(i).add(b.get(i)));
				}
				return juntos;
			});
		}
		return soma;
	}

	/** Todos os produtos vendidos, por categoria e em ordem de faturamento, com subtotais. */
	private PdfPTable produtos() {
		PdfPTable tabela = tabela(1, new float[] {4.4f, 1.4f, 2.4f, 2.4f, 2.4f, 2.6f}, "Produto", "Unidades",
				vendas.meses().get(0).format(MES_CURTO), vendas.meses().get(1).format(MES_CURTO),
				vendas.meses().get(2).format(MES_CURTO), "Total");
		Map<String, List<VendasTrimestre.Produto>> porCategoria = vendas.produtos().stream()
				.sorted(Comparator.comparing(VendasTrimestre.Produto::total).reversed()
						.thenComparing(VendasTrimestre.Produto::nome))
				.collect(Collectors.groupingBy(VendasTrimestre.Produto::categoria, TreeMap::new, Collectors.toList()));
		Map<String, List<BigDecimal>> subtotais = categorias();
		porCategoria.forEach((categoria, produtos) -> {
			long unidades = produtos.stream().mapToLong(VendasTrimestre.Produto::quantidade).sum();
			linhaProduto(tabela, NEGRITO, categoria, unidades, subtotais.get(categoria));
			for (VendasTrimestre.Produto p : produtos) {
				linhaProduto(tabela, TEXTO, p.nome(), p.quantidade(), p.porMes());
			}
		});
		return tabela;
	}

	private void linhaProduto(PdfPTable tabela, Font fonte, String nome, long unidades, List<BigDecimal> porMes) {
		tabela.addCell(celula(nome, fonte, false));
		tabela.addCell(celula(inteiro.format(unidades), fonte, true));
		BigDecimal total = BigDecimal.ZERO;
		for (BigDecimal valor : porMes) {
			tabela.addCell(celula(moeda.format(valor), fonte, true));
			total = total.add(valor);
		}
		tabela.addCell(celula(moeda.format(total), fonte, true));
	}

	private PdfPTable clientes() {
		PdfPTable tabela = tabela(2, new float[] {4, 3.4f, 1.6f, 2.8f}, "Cliente", "Cidade", "Vendas", "Faturamento");
		for (VendasTrimestre.Cliente c : vendas.clientes()) {
			linha(tabela, 2, c.nome(), c.cidade() + "/" + c.uf(), inteiro.format(c.vendas()), moeda.format(c.total()));
		}
		return tabela;
	}

	private static void secao(Document pdf, String titulo) {
		Paragraph paragrafo = new Paragraph(titulo, SECAO);
		paragrafo.setSpacingBefore(14);
		paragrafo.setSpacingAfter(6);
		pdf.add(paragrafo);
	}

	/** As primeiras {@code textos} colunas ficam à esquerda; as demais são números, à direita. */
	private static PdfPTable tabela(int textos, float[] larguras, String... cabecalho) {
		PdfPTable tabela = new PdfPTable(larguras);
		tabela.setWidthPercentage(100);
		for (int i = 0; i < cabecalho.length; i++) {
			tabela.addCell(celula(cabecalho[i], DISCRETO, i >= textos));
		}
		tabela.setHeaderRows(1);
		return tabela;
	}

	private static void linha(PdfPTable tabela, int textos, String... valores) {
		for (int i = 0; i < valores.length; i++) {
			tabela.addCell(celula(valores[i], TEXTO, i >= textos));
		}
	}

	private static PdfPCell celula(String valor, Font fonte, boolean numero) {
		PdfPCell celula = new PdfPCell(new Phrase(valor, fonte));
		celula.setBorder(PdfPCell.BOTTOM);
		celula.setBorderColor(LINHA);
		celula.setPadding(4);
		celula.setHorizontalAlignment(numero ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
		return celula;
	}

	/** Desenha o gráfico como vetor: mais nítido e com bem menos memória por requisição que um bitmap. */
	private static Image imagem(PdfWriter escritor, JFreeChart grafico, Document pdf) {
		float largura = pdf.right() - pdf.left();
		float altura = 215;
		PdfTemplate area = escritor.getDirectContent().createTemplate(largura, altura);
		Graphics2D g = area.createGraphics(largura, altura);
		grafico.draw(g, new Rectangle2D.Float(0, 0, largura, altura));
		g.dispose();
		return Image.getInstance(area);
	}
}
