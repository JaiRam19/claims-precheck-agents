package dev.jayram.spring_ai_graph_demo;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Table extraction tests for the policy PDFs. No Spring context and no database are needed.
 *
 * 1. extractsAllTables: runs for each of the 7 PDFs. It scans every page, prints one line per table
 *    with the file name, page(s), main heading, table heading or description, and row count, and writes
 *    the full tables to target/table-reports/<file>.txt (open these files to verify the content).
 *    It fails when a table has no main heading, fewer than 2 rows, or uneven column counts.
 * 2. The other tests check known tables (continued table, wrapped heading, description, fact table).
 */
class TabulaTablesTest {

    private static final Path POLICIES = Path.of("src/main/resources/policies");

    static Stream<Path> policyPdfs() throws IOException {
        try (Stream<Path> files = Files.list(POLICIES)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".pdf")).sorted().toList().stream();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("policyPdfs")
    void extractsAllTables(Path pdf) throws IOException {
        Path report = Path.of("target", "table-reports", pdf.getFileName() + ".txt");

        TableScan.Result result = TableScan.scan(pdf, report, System.out);

        assertThat(result.tables()).as("tables found in " + result.fileName()).isGreaterThan(0);
        assertThat(result.problems()).as("problems in " + result.fileName()).isEmpty();
    }

    // ---------------------------------------------------------------- known tables

    private static List<TabulaTableExperiment.TableInfo> tablesOn(String fileName, int page) throws IOException {
        File pdf = POLICIES.resolve(fileName).toFile();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new TabulaTableExperiment(document).extractTables(page, false);
        }
    }

    @Test
    void factTableHasMainHeadingOnly() throws IOException {
        var tables = tablesOn("03_Procedure_Coverage_Guide_2026.pdf", 61);

        assertThat(tables).hasSize(1);
        var t = tables.get(0);
        assertThat(t.main()).isEqualTo("CPT 73560: X-ray knee, 1 or 2 views");
        assertThat(t.tableHeading()).isEmpty();
        assertThat(t.description()).isEmpty();
        assertThat(t.rows()).hasSize(9);
        assertThat(t.rows().get(1)).containsExactly("Procedure code", "73560");
    }

    @Test
    void tableContinuedOnNextPageIsOneTable() throws IOException {
        // the table starts on page 117; it must give the same result when asked from page 118
        for (int page : new int[]{117, 118}) {
            var tables = tablesOn("03_Procedure_Coverage_Guide_2026.pdf", page);

            assertThat(tables).hasSize(1);
            var t = tables.get(0);
            assertThat(t.startPage()).isEqualTo(117);
            assertThat(t.endPage()).isEqualTo(118);
            assertThat(t.main()).isEqualTo("CPT 77049: MRI both breasts without and with contrast");
            assertThat(t.tableHeading()).isEqualTo("Related codes in the same category");
            assertThat(t.rows()).hasSize(7); // header row once + 6 codes
            assertThat(t.rows().get(0)).containsExactly("Code", "Description", "Status", "Allowable");
        }
    }

    @Test
    void headingThatWrapsOverTwoLinesIsJoined() throws IOException {
        var tables = tablesOn("04_Prior_Authorization_Guide_2026.pdf", 18);

        assertThat(tables).hasSize(1);
        assertThat(tables.get(0).main())
                .isEqualTo("Authorization criteria for CPT 74177: CT abdomen and pelvis with contrast");
    }

    @Test
    void tableWithoutHeadingUsesTheParagraphAboveAsDescription() throws IOException {
        var tables = tablesOn("01_Evergreen_Gold_PPO_2026_Evidence_of_Coverage.pdf", 5);

        assertThat(tables).hasSize(1);
        var t = tables.get(0);
        assertThat(t.main()).isEqualTo("Worked cost-sharing examples");
        assertThat(t.tableHeading()).isEmpty();
        assertThat(t.description()).startsWith("These examples show how the member share is calculated.");
    }

    @Test
    void pageWithTwoTablesGivesEachItsOwnHeading() throws IOException {
        var tables = tablesOn("01_Evergreen_Gold_PPO_2026_Evidence_of_Coverage.pdf", 10);

        assertThat(tables).hasSize(2);
        assertThat(tables.get(0).main()).isEqualTo("Benefit: Diagnostic Ultrasound");
        assertThat(tables.get(1).main()).isEqualTo("Benefit: Laboratory Services");
        assertThat(tables.get(1).tableHeading()).isEqualTo("Codes in this category");
    }

    @Test
    void tableOverSeveralPagesIsJoined() throws IOException {
        var tables = tablesOn("04_Prior_Authorization_Guide_2026.pdf", 5);

        assertThat(tables).hasSize(1);
        var t = tables.get(0);
        assertThat(t.main()).isEqualTo("Authorization status by code");
        assertThat(t.startPage()).isEqualTo(3);
        assertThat(t.endPage()).isEqualTo(7);
        assertThat(t.rows().size()).isGreaterThan(100);
    }
}
