package dev.jayram.spring_ai_graph_demo.rag;

import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.List;

public class TextOutsideTablesStripper extends PDFTextStripper {

    private final List<Rectangle2D> tableAreas;

    TextOutsideTablesStripper(List<Rectangle2D> tableAreas) throws IOException {
        this.tableAreas = tableAreas;
    }

    @Override
    protected void processTextPosition(TextPosition text) {
        for (Rectangle2D area : tableAreas) {
            if (area.contains(text.getXDirAdj(), text.getYDirAdj())) return;   // inside a table: skip
        }
        super.processTextPosition(text);
    }
}
