package dev.jayram.spring_ai_graph_demo.rag;

import org.apache.pdfbox.pdmodel.PDDocument;
import technology.tabula.ObjectExtractor;
import technology.tabula.Table;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;

import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class PageTextWithoutTables {

    private final PDDocument document;
    private final ObjectExtractor extractor;
    private final SpreadsheetExtractionAlgorithm algorithm = new SpreadsheetExtractionAlgorithm();

    public PageTextWithoutTables(PDDocument document) {
        this.document = document;
        this.extractor = new ObjectExtractor(document);
    }

    /** Text of one page (1-based) with everything inside tables left out. */
    public String read(int pageNumber) throws IOException {
        // 1. rectangle of every table on the page
        List<Rectangle2D> tableAreas = new ArrayList<>();
        for (Table t : algorithm.extract(extractor.extract(pageNumber))) {
            tableAreas.add(new Rectangle2D.Double(
                    t.getLeft() - 1, t.getTop() - 1, t.getWidth() + 2, t.getHeight() + 2));
        }

        // 2. read only this page, skipping characters inside those rectangles
        TextOutsideTablesStripper stripper = new TextOutsideTablesStripper(tableAreas);
        stripper.setStartPage(pageNumber);
        stripper.setEndPage(pageNumber);
        return stripper.getText(document);
    }

}
