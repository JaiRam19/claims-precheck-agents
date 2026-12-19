package dev.jayram.spring_ai_graph_demo;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.RectangularTextContainer;
import technology.tabula.Table;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Experiment: extract tables, with their headings or description, from a policy PDF
 * (Java version of scripts/pdfplumber_table_experiment.py). Run the main method from IntelliJ.
 *
 * For every table it prints:
 *   Main heading  : the entry heading, e.g. "CPT 73560: X-ray knee, 1 or 2 views"
 *   Table heading : the section heading just above the table
 *   Description   : only if the table has no table heading: the paragraph directly above it
 *                   (nothing is printed when there is none)
 *
 * A table that continues on the next page is handled as ONE table: the header row repeated on the
 * next page is dropped, and the headings come from where the table started.
 * Headings are found by FONT: 15 pt bold = main heading, 11.5 pt bold = section (table) heading.
 *
 * Usage: main(args) with optional args: <pdf path> <page number>
 */
public class TabulaTableExperiment {

    private static final String DEFAULT_PDF = "src/main/resources/policies/03_Procedure_Coverage_Guide_2026.pdf";
    private static final int DEFAULT_PAGE = 61; // 1-based

    private static final double MAIN_SIZE = 14;      // >= this and bold: main heading
    private static final double SECTION_SIZE = 11;   // >= this and bold: section heading
    private static final double BODY_MIN = 9, BODY_MAX = 10.5; // normal paragraph font size

    /** One word on a page. top/bottom are measured from the top of the page. */
    record Word(String text, double x0, double top, double bottom, double size, String font) {
        boolean bold() { return font.contains("Bold"); }
    }

    /** A heading line: top, font size and text. */
    record Heading(double top, double size, String text) {}

    /** One extracted table with its headings. tableHeading and description are "" when not found. */
    record TableInfo(int startPage, int endPage, String main, String tableHeading, String description,
                     List<List<String>> rows) {
        String pages() { return startPage == endPage ? "page " + startPage : "pages " + startPage + "-" + endPage; }
    }

    /** All rows of one table, possibly joined over several pages. */
    record Merged(List<List<String>> rows, int lastPage) {}

    private final PDDocument document;
    private final ObjectExtractor extractor;
    private final SpreadsheetExtractionAlgorithm algorithm = new SpreadsheetExtractionAlgorithm();
    private final Map<Integer, List<Word>> wordCache = new HashMap<>();
    private final Map<Integer, List<Table>> tableCache = new HashMap<>();

    TabulaTableExperiment(PDDocument document) {
        this.document = document;
        this.extractor = new ObjectExtractor(document);
    }

    // ---------------------------------------------------------------- page data (pages are 1-based)

    /** Words of a page with position, font size and font name. */
    List<Word> words(int page) throws IOException {
        List<Word> cached = wordCache.get(page);
        if (cached != null) return cached;
        List<Word> result = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> positions) {
                if (positions.isEmpty() || text.isBlank()) return;
                TextPosition first = positions.get(0);
                double top = Double.MAX_VALUE, bottom = 0;
                for (TextPosition p : positions) {
                    top = Math.min(top, p.getYDirAdj() - p.getHeightDir());
                    bottom = Math.max(bottom, p.getYDirAdj());
                }
                result.add(new Word(text.trim(), first.getXDirAdj(), top, bottom,
                        first.getFontSizeInPt(), first.getFont().getName()));
            }
        };
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        stripper.getText(document);
        wordCache.put(page, result);
        return result;
    }

    List<Table> tables(int page) throws IOException {
        List<Table> cached = tableCache.get(page);
        if (cached != null) return cached;
        List<Table> result = algorithm.extract(extractor.extract(page));
        tableCache.put(page, result);
        return result;
    }

    static List<List<String>> rowsOf(Table table) {
        List<List<String>> rows = new ArrayList<>();
        for (List<RectangularTextContainer> row : table.getRows()) {
            List<String> cells = new ArrayList<>();
            for (RectangularTextContainer cell : row) {
                // keep a space where a long cell wrapped onto a second line
                cells.add(cell.getText(true).replaceAll("[\\r\\n]+", " ").trim());
            }
            rows.add(cells);
        }
        return rows;
    }

    static List<String> normRow(List<String> row) {
        List<String> out = new ArrayList<>();
        for (String c : row) out.add(String.join(" ", c.trim().split("\\s+")));
        return out;
    }

    // ---------------------------------------------------------------- headings

    /** Heading-style lines (bold, >= 11 pt) in reading order. Only lines above 'above' when given. */
    List<Heading> headingLines(int page, Double above) throws IOException {
        // group the words of each line: same top and same size
        Map<String, List<Word>> lines = new java.util.TreeMap<>();
        for (Word w : words(page)) {
            if (!w.bold() || w.size() < SECTION_SIZE) continue;
            if (above != null && w.top() >= above) continue;
            String key = String.format(Locale.ROOT, "%08.0f|%.1f", (double) Math.round(w.top()), (double) Math.round(w.size() * 10) / 10);
            lines.computeIfAbsent(key, k -> new ArrayList<>()).add(w);
        }
        List<Heading> out = new ArrayList<>();
        for (List<Word> ws : lines.values()) {
            ws.sort((a, b) -> Double.compare(a.x0(), b.x0()));
            StringBuilder text = new StringBuilder();
            for (Word w : ws) text.append(text.length() == 0 ? "" : " ").append(w.text());
            double top = ws.get(0).top();
            double size = Math.round(ws.get(0).size() * 10) / 10.0;
            // a long heading wraps onto a second line: same size, right below the previous line
            if (!out.isEmpty()) {
                Heading prev = out.get(out.size() - 1);
                if (prev.size() == size && top - prev.top() <= size * 1.8) {
                    out.set(out.size() - 1, new Heading(top, size, prev.text() + " " + text));
                    continue;
                }
            }
            out.add(new Heading(top, size, text.toString()));
        }
        return out;
    }

    /** {main heading, section heading} of the table starting at tableTop on this page. */
    String[] findHeadings(int page, double tableTop) throws IOException {
        List<Heading> lines = headingLines(page, tableTop);
        int p = page;
        while (lines.stream().noneMatch(h -> h.size() >= MAIN_SIZE) && p > 1) {
            p--;
            List<Heading> all = new ArrayList<>(headingLines(p, null));
            all.addAll(lines);
            lines = all;
        }
        String main = "", section = "";
        for (Heading h : lines) {
            if (h.size() >= MAIN_SIZE) { main = h.text(); section = ""; }
            else section = h.text();
        }
        return new String[]{main, section};
    }

    /** The paragraph directly above the table. "" when a heading, bullet list or another table is above. */
    String findDescription(int page, double tableTop) throws IOException {
        List<Word> all = words(page);
        List<Double> bulletTops = new ArrayList<>();
        for (Word w : all) if (!w.bold() && w.size() > 11 && w.size() < 13 && w.text().length() == 1) bulletTops.add(w.top());

        Map<Long, List<Word>> lines = new java.util.TreeMap<>(java.util.Comparator.reverseOrder());
        for (Word w : all) {
            if (w.bottom() <= tableTop + 1 && w.size() >= BODY_MIN && w.size() <= BODY_MAX && !w.bold()) {
                lines.computeIfAbsent(Math.round(w.top()), k -> new ArrayList<>()).add(w);
            }
        }
        List<String> para = new ArrayList<>();
        Double lastTop = null;
        for (Map.Entry<Long, List<Word>> e : lines.entrySet()) {          // nearest to the table first
            List<Word> ws = e.getValue();
            ws.sort((a, b) -> Double.compare(a.x0(), b.x0()));
            double top = e.getKey();
            double bottom = ws.stream().mapToDouble(Word::bottom).max().orElse(top);
            boolean bullet = bulletTops.stream().anyMatch(bt -> Math.abs(top - bt) < 6);
            if (lastTop == null) {
                if (bullet || tableTop - bottom > 30) break;
            } else if (bullet || lastTop - top > BODY_MAX * 1.6) {          // gap: the paragraph ended
                break;
            }
            StringBuilder line = new StringBuilder();
            for (Word w : ws) line.append(line.length() == 0 ? "" : " ").append(w.text());
            para.add(0, line.toString());
            lastTop = top;
        }
        return String.join(" ", para);
    }

    // ---------------------------------------------------------------- tables over several pages

    /** True when the first table of this page continues the last table of the previous page. */
    boolean isContinuation(int page) throws IOException {
        if (page <= 1) return false;
        List<Table> tables = tables(page), prevTables = tables(page - 1);
        if (tables.isEmpty() || prevTables.isEmpty()) return false;
        Table first = tables.get(0), last = prevTables.get(prevTables.size() - 1);
        for (Word w : words(page)) if (w.top() < first.getTop() - 1 && w.size() >= 8.5) return false;
        for (Word w : words(page - 1)) if (w.top() > last.getBottom() && w.size() >= 8.5) return false;
        List<List<String>> a = rowsOf(first), b = rowsOf(last);
        return !a.isEmpty() && !b.isEmpty() && normRow(a.get(0)).equals(normRow(b.get(0)));
    }

    /** {page, table index} where this (possibly continued) table starts. */
    int[] startOf(int page, int tableIndex) throws IOException {
        while (tableIndex == 0 && isContinuation(page)) {
            page--;
            tableIndex = tables(page).size() - 1;
        }
        return new int[]{page, tableIndex};
    }

    /** All rows of the table starting here, joined across pages (repeated header row dropped). */
    Merged merge(int page, int tableIndex) throws IOException {
        List<List<String>> rows = new ArrayList<>(rowsOf(tables(page).get(tableIndex)));
        boolean lastOnPage = tableIndex == tables(page).size() - 1;
        while (lastOnPage && page < document.getNumberOfPages() && isContinuation(page + 1)) {
            page++;
            List<Table> next = tables(page);
            List<List<String>> nextRows = rowsOf(next.get(0));
            rows.addAll(nextRows.subList(1, nextRows.size()));
            lastOnPage = next.size() == 1;
        }
        return new Merged(rows, page);
    }

    // ---------------------------------------------------------------- main

    /**
     * All tables on a page. With onlyStartingHere = true, a table that continues from the previous
     * page is skipped (it was already returned for the page where it starts).
     */
    List<TableInfo> extractTables(int pageNumber, boolean onlyStartingHere) throws IOException {
        List<TableInfo> result = new ArrayList<>();
        List<Table> tables = tables(pageNumber);
        for (int t = 0; t < tables.size(); t++) {
            int[] start = startOf(pageNumber, t);
            if (onlyStartingHere && start[0] != pageNumber) continue;
            int sPage = start[0];
            double top = tables(sPage).get(start[1]).getTop();
            Merged merged = merge(sPage, start[1]);

            String[] headings = findHeadings(sPage, top);
            String description = headings[1].isEmpty() ? findDescription(sPage, top) : "";
            result.add(new TableInfo(sPage, merged.lastPage(), headings[0], headings[1], description, merged.rows()));
        }
        return result;
    }

    void print(int pageNumber) throws IOException {
        List<TableInfo> tables = extractTables(pageNumber, false);
        System.out.println("Tables found on page " + pageNumber + ": " + tables.size());

        int n = 1;
        for (TableInfo t : tables) {
            System.out.println("--- Table " + n++ + " ---");
            System.out.println(t.startPage() == t.endPage()
                    ? "Page         : " + t.startPage()
                    : "Pages        : " + t.startPage() + "-" + t.endPage());
            System.out.println("Main heading : " + t.main());
            if (!t.tableHeading().isEmpty()) System.out.println("Table heading: " + t.tableHeading());
            else if (!t.description().isEmpty()) System.out.println("Description  : " + t.description());
            for (List<String> row : t.rows()) {
                StringBuilder line = new StringBuilder();
                for (String cell : row) line.append("[").append(cell).append("] ");
                System.out.println(line.toString().trim());
            }
        }
    }

    public static void main(String[] args) throws Exception {
        File pdf = new File(args.length > 0 ? args[0] : DEFAULT_PDF);
        int pageNumber = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_PAGE;

        try (PDDocument document = Loader.loadPDF(pdf)) {
            new TabulaTableExperiment(document).print(pageNumber);
        }
    }
}
