package br.edu.utfpr.tcc.relatorio;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.ValueAxis;
import org.jfree.chart.plot.Plot;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.StandardBarPainter;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

/** Gráficos do relatório. Os três meses usam o mesmo azul, do mais claro (antigo) ao mais escuro. */
final class GraficosVendas {

	private static final Color[] CORES = {new Color(0x84b9f3), new Color(0x257de0), new Color(0x0e3d7e)};
	private static final Color TEXTO = new Color(0x666666);
	private static final Color GRADE = new Color(0xe0e0e0);
	private static final Font FONTE = new Font(Font.SANS_SERIF, Font.PLAIN, 9);
	private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMM/yyyy", RelatorioPdf.PT_BR);

	private GraficosVendas() {
	}

	static JFreeChart acumuladoPorDia(VendasTrimestre vendas) {
		XYSeriesCollection dados = new XYSeriesCollection();
		for (YearMonth mes : vendas.meses()) {
			XYSeries serie = new XYSeries(mes.format(MES));
			BigDecimal acumulado = BigDecimal.ZERO;
			for (VendasTrimestre.Dia dia : vendas.dias()) {
				if (YearMonth.from(dia.data()).equals(mes)) {
					acumulado = acumulado.add(dia.total());
					serie.add(dia.data().getDayOfMonth(), acumulado);
				}
			}
			dados.addSeries(serie);
		}
		JFreeChart grafico = ChartFactory.createXYLineChart(null, "Dia do mês", "R$ milhões", dados);
		var plot = grafico.getXYPlot();
		for (int i = 0; i < CORES.length; i++) {
			plot.getRenderer().setSeriesPaint(i, CORES[i]);
			plot.getRenderer().setSeriesStroke(i, new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		}
		plot.setDomainGridlinesVisible(false);
		plot.setRangeGridlinePaint(GRADE);
		plot.setRangeGridlineStroke(new BasicStroke(0.5f));
		plot.getDomainAxis().setRange(1, 31);
		plot.getDomainAxis().setStandardTickUnits(NumberAxis.createIntegerTickUnits());
		estilizar(grafico, plot, plot.getRangeAxis());
		plot.getDomainAxis().setLabelFont(FONTE);
		plot.getDomainAxis().setTickLabelFont(FONTE);
		plot.getDomainAxis().setLabelPaint(TEXTO);
		plot.getDomainAxis().setTickLabelPaint(TEXTO);
		return grafico;
	}

	static JFreeChart porCategoria(VendasTrimestre vendas, Map<String, List<BigDecimal>> categorias) {
		DefaultCategoryDataset dados = new DefaultCategoryDataset();
		categorias.forEach((categoria, porMes) -> {
			for (int i = 0; i < porMes.size(); i++) {
				dados.addValue(porMes.get(i), vendas.meses().get(i).format(MES), categoria);
			}
		});
		JFreeChart grafico = ChartFactory.createBarChart(null, null, "R$ milhões", dados);
		var plot = grafico.getCategoryPlot();
		BarRenderer barras = (BarRenderer) plot.getRenderer();
		barras.setBarPainter(new StandardBarPainter());
		barras.setShadowVisible(false);
		barras.setItemMargin(0.06);
		for (int i = 0; i < CORES.length; i++) {
			barras.setSeriesPaint(i, CORES[i]);
		}
		plot.setRangeGridlinePaint(GRADE);
		plot.setRangeGridlineStroke(new BasicStroke(0.5f));
		plot.getDomainAxis().setTickLabelFont(FONTE);
		plot.getDomainAxis().setTickLabelPaint(TEXTO);
		plot.getDomainAxis().setMaximumCategoryLabelWidthRatio(1.6f);   // não corta os nomes
		estilizar(grafico, plot, plot.getRangeAxis());
		return grafico;
	}

	private static void estilizar(JFreeChart grafico, Plot plot, ValueAxis valores) {
		grafico.setBackgroundPaint(Color.WHITE);
		grafico.getLegend().setItemFont(FONTE);
		grafico.getLegend().setItemPaint(TEXTO);
		grafico.getLegend().setFrame(org.jfree.chart.block.BlockBorder.NONE);
		plot.setBackgroundPaint(Color.WHITE);
		plot.setOutlineVisible(false);
		valores.setLabelFont(FONTE);
		valores.setTickLabelFont(FONTE);
		valores.setLabelPaint(TEXTO);
		valores.setTickLabelPaint(TEXTO);
		((NumberAxis) valores).setNumberFormatOverride(
				new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(RelatorioPdf.PT_BR)) {
					@Override
					public StringBuffer format(double valor, StringBuffer saida, java.text.FieldPosition posicao) {
						return super.format(valor / 1_000_000, saida, posicao);
					}
				});
	}
}
