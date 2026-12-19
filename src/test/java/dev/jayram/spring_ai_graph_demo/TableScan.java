package dev.jayram.spring_ai_graph_demo;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Scans every page of a policy PDF, extracts all tables with {@link TabulaTableExperiment},
 * prints one summary line per table (with the file name) and writes the full tables to a report file.
 * Used by {@link TabulaTablesTest}.
 */
public class TableScan {

    /** Result of scanning one PDF. */
    public record Result(String fileName, int pages, int tables, List<String> problems) {}

    public static Result scan(Path pdf, Path reportFile, PrintStream console) throws IOException {
        String fileName = pdf.getFileName().toString();
        List<String> problems = new ArrayList<>();
        StringBuilder report = new StringBuilder();
        int tableCount = 0;
        int pageCount;

        console.println("==================================================================");
        console.println("FILE: " + fileName);
        console.println("==================================================================");

        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            pageCount = document.getNumberOfPages();
            TabulaTableExperiment extractor = new TabulaTableExperiment(document);

            for (int page = 1; page <= pageCount; page++) {
                for (TabulaTableExperiment.TableInfo t : extractor.extractTables(page, true)) {
                    tableCount++;
                    String context = !t.tableHeading().isEmpty() ? "heading: " + t.tableHeading()
                            : !t.description().isEmpty() ? "description: " + t.description() : "";
                    String summary = fileName + " | " + t.pages() + " | main: " + t.main()
                            + (context.isEmpty() ? "" : " | " + context) + " | rows: " + t.rows().size();
                    console.println(summary);

                    report.append("FILE: ").append(fileName).append('\n')
                            .append(t.pages().toUpperCase().charAt(0)).append(t.pages().substring(1)).append('\n')
                            .append("Main heading : ").append(t.main()).append('\n');
                    if (!t.tableHeading().isEmpty()) report.append("Table heading: ").append(t.tableHeading()).append('\n');
                    if (!t.description().isEmpty()) report.append("Description  : ").append(t.description()).append('\n');
                    for (List<String> row : t.rows()) {
                        for (String cell : row) report.append('[').append(cell).append("] ");
                        report.append('\n');
                    }
                    report.append('\n');

                    // checks
                    String where = fileName + " " + t.pages();
                    if (t.main().isBlank()) problems.add(where + ": no main heading");
                    if (t.rows().size() < 2) problems.add(where + ": table has fewer than 2 rows");
                    int columns = t.rows().isEmpty() ? 0 : t.rows().get(0).size();
                    for (List<String> row : t.rows()) {
                        if (row.size() != columns) { problems.add(where + ": rows have different column counts"); break; }
                    }
                    if (t.rows().stream().flatMap(List::stream).allMatch(String::isBlank)) problems.add(where + ": table is empty");
                }
            }
        }

        Files.createDirectories(reportFile.getParent());
        Files.writeString(reportFile, report.toString(), StandardCharsets.UTF_8);
        console.println("-> " + tableCount + " tables in " + pageCount + " pages, " + problems.size()
                + " problem(s). Full tables: " + reportFile);
        for (String p : problems) console.println("   PROBLEM: " + p);
        return new Result(fileName, pageCount, tableCount, problems);
    }
}
