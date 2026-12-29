package com.terrawatch.cli;

import java.util.List;
import java.util.stream.IntStream;

/** Lines up text in columns. */
final class Table {

	private Table() {
	}

	static String of(List<String> header, List<List<String>> rows) {
		int[] widths = IntStream.range(0, header.size())
			.map((column) -> Math.max(header.get(column).length(),
					rows.stream().mapToInt((row) -> row.get(column).length()).max().orElse(0)))
			.toArray();
		StringBuilder text = new StringBuilder(line(header, widths));
		rows.forEach((row) -> text.append(System.lineSeparator()).append(line(row, widths)));
		return text.toString();
	}

	private static String line(List<String> cells, int[] widths) {
		StringBuilder line = new StringBuilder();
		for (int i = 0; i < cells.size(); i++) {
			line.append(cells.get(i)).append(" ".repeat(widths[i] - cells.get(i).length() + 2));
		}
		return line.toString().stripTrailing();
	}

}
