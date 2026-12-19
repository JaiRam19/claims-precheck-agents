package dev.jayram.spring_ai_graph_demo.rag;

import dev.jayram.spring_ai_graph_demo.util.PolicyDocMetaData;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyIngestionService {

    private final VectorStore vectorStore;
    private final ResourcePatternResolver patternResolver;
    private final PdfTableExtractor pdfTableExtractor;
    private final JdbcTemplate jdbcTemplate;
    private static final int ROWS_PER_CHUNK = 15;
    private static final Pattern CPT = Pattern.compile("\\bCPT (\\d{5})\\b");
    private static final Pattern ICD10 = Pattern.compile("^([A-Z]\\d{2}(?:\\.\\w{1,4})?):");

    //@PostConstruct
    public void testLoads() {
        if (findPolicyFiles().size() > 0) {
            findPolicyFiles().forEach(file -> log.info("File Name: {}", file.getFilename()));

            List<List<Document>> docs = new ArrayList<>();

            for (Resource resource : findPolicyFiles()) {
                docs.add(readPdf(resource));
            }
            if (Objects.nonNull(docs)) {
                long totalPages = docs.stream().flatMap(pages -> pages.stream()).count();
                log.info("Files are red and total pages: {}", totalPages);
            }

            List<List<Document>> chunksPerPage = new ArrayList<>();

            for (List<Document> pages : docs) {
                chunksPerPage.add(splitDocs(pages));
            }

            if (Objects.nonNull(chunksPerPage)) {
                long totalChunks = chunksPerPage.stream().flatMap(chunks -> chunks.stream()).count();
                log.info("Each page has been splitted into multiple chunks and total chunks: {}", totalChunks);
                double averageChunkSize = chunksPerPage.stream()
                        .flatMap(chunks -> chunks.stream())
                        .mapToInt(chunk -> chunk.getText().length())
                        .average().orElse(0.0);
                log.info("Average Chunk size in chars: {}", averageChunkSize);
                Document firstChunk = chunksPerPage.stream().flatMap(chunks -> chunks.stream()).toList().getFirst();
                log.info("First Chunk metadata ==> {}", firstChunk.getMetadata());
                log.info("First Chunk ==> {}", firstChunk);
            }

            List<List<Document>> tables = new ArrayList<>();
            //extracting tables in each document
            for (Resource resource : findPolicyFiles()) {
                tables.add(readTables(resource));
            }
            List<Document> totalTables = tables.stream().flatMap(innerTables -> innerTables.stream()).toList();
            log.info("Total tables count: {}", totalTables.size());
            for(Document table : totalTables){
                log.info("Table Text ==>\n {}",table.getText());
                log.info("Metadata ==> \n {}", table.getMetadata());
                System.out.println("=======================================================================");
            }

        } else {
            System.out.printf(String.format("No files loaded the resource size is: ", findPolicyFiles().size()));
        }
    }

    //find policy pdf documents present in the resource/policies folder
    private List<Resource> findPolicyFiles() {
        try {
            return Arrays.stream(patternResolver.getResources("classpath:policies/*.pdf")).toList();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    //read policy PDFs
    private List<Document> readPdf(Resource pdf) {
        /*PdfDocumentReaderConfig config = PdfDocumentReaderConfig.builder()
                .withPagesPerDocument(1) // 1 page = 1 Document (this is the default)
                .build();

        //read each page from pdf and convert it into a document, finally we will get list of documents means we are converting all the pages into document to process
        List<Document> documents = new PagePdfDocumentReader(pdf, config).get();

        //define policy number for file 1 and 2
        String policyNumber = pdf.getFilename().startsWith("01_") ? "POL-5001"
                : pdf.getFilename().startsWith("02_") ? "POL-5002"
                : null;

        //assign meta data for docs
        for (Document doc : documents) {
            doc.getMetadata().put("source_file", pdf.getFilename());
            doc.getMetadata().put("doc_type", PolicyDocMetaData.DOC_TYPES.get((pdf.getFilename().substring(0, 3))));
            if (Objects.nonNull(policyNumber)) {
                doc.getMetadata().put("policy_number", policyNumber);
            }
        }*/

        String fileName = pdf.getFilename();
        String docType = PolicyDocMetaData.DOC_TYPES.get(fileName.substring(0, 3));
        String policyNumber = fileName.startsWith("01_") ? "POL-5001"
                : fileName.startsWith("02_") ? "POL-5002"
                : null;

        List<Document> documents = new ArrayList<>();
        try (PDDocument pdfDoc = Loader.loadPDF(pdf.getContentAsByteArray())) {
            PageTextWithoutTables reader = new PageTextWithoutTables(pdfDoc);

            for (int page = 1; page <= pdfDoc.getNumberOfPages(); page++) {
                // read the page without table text, and remove the repeated footer line
                String text = reader.read(page)
                        .replaceAll("(?m)^Evergreen Health Plan \\|.*$", "")
                        .trim();
                if (text.isBlank()) continue;   // page that contains only a table

                Document doc = new Document(text);
                doc.getMetadata().put("source_file", fileName);
                doc.getMetadata().put("doc_type", docType);
                doc.getMetadata().put("page_number", page);
                doc.getMetadata().put("content_type", "text");
                if (policyNumber != null) {
                    doc.getMetadata().put("policy_number", policyNumber);
                }
                documents.add(doc);
            }
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + fileName, e);
        }
        return documents;
    }

    //split the documents/pages into chunks from each PDF
    public List<Document> splitDocs(List<Document> documents) {

        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(350)
                .withChunkOverlap(50)
                .withMinChunkSizeChars(200)
                .withMinChunkLengthToEmbed(40)
                .withPunctuationMarks(List.of('.', '?', '!', '\n', ';'))
                .withMaxNumChunks(10_000)
                .withKeepSeparator(true)
                .build();

        return splitter.apply(documents);
    }

    //extract tables from pages of each doc
    List<Document> readTables(Resource pdf) {
        List<Document> tableDocs = new ArrayList<>();
        String fileName = pdf.getFilename();
        String policyNumber = fileName.startsWith("01_") ? "POL-5001"
                : fileName.startsWith("02_") ? "POL-5002"
                : null;
        try (PDDocument pdfDoc = Loader.loadPDF(pdf.getContentAsByteArray())) {
            PdfTableExtractor tableExtractor = new PdfTableExtractor(pdfDoc);

            for (int page = 1; page <= pdfDoc.getNumberOfPages(); page++) {
                List<PdfTableExtractor.TableInfo> tableInfos = tableExtractor.extractTables(page, true);

                for (PdfTableExtractor.TableInfo tableInfo : tableInfos) {
                    tableDocs.add(toDocument(tableInfo, fileName, PolicyDocMetaData.DOC_TYPES.get(fileName.substring(0, 3)), policyNumber));
                }
            }
            return tableDocs;
        } catch (IOException e) {
            throw new RuntimeException("Could not read tables from " + pdf.getFilename(), e);
        }
    }

    //convert each extraction table into a doc
    private Document toDocument(PdfTableExtractor.TableInfo table, String fileName, String docType, String policyNumber) {

        List<List<String>> rows = table.rows();
        List<String> header = rows.get(0);
        List<List<String>> body = rows.subList(1, rows.size());

        // 1. the context lines that start every chunk of this table
        StringBuilder text = new StringBuilder("Main Heading: ").append(table.main()).append('\n');
        if (!table.tableHeading().isEmpty()) {
            text.append("Table Heading: ").append(table.tableHeading()).append('\n');
        } else if (!table.description().isEmpty()) {
            text.append("Table Description: ").append(table.description()).append('\n');
        }

        Document doc = new Document(text.append(formatTable(rows).trim()).toString());
        doc.getMetadata().put("content_type", "table");
        doc.getMetadata().put("source_file", fileName);
        doc.getMetadata().put("doc_type", docType);
        doc.getMetadata().put("page_number", table.startPage());
        if (policyNumber != null) doc.getMetadata().put("policy_number", policyNumber);

        Matcher cpt = CPT.matcher(table.main());
        if (cpt.find()) {
            doc.getMetadata().put("cpt", cpt.group(1));
        }
        Matcher icd = ICD10.matcher(table.main());
        if (icd.find()) {
            doc.getMetadata().put("icd10", icd.group(1));
        }

        return doc;
    }

    //format table before converting into doc
    private String formatTable(List<List<String>> rows) {
        List<String> header = rows.get(0);
        List<List<String>> body = rows.subList(1, rows.size());

        // two-column fact tables (Item | Detail): "label: value" lines, no header needed
        if (header.size() == 2 && header.get(0).equals("Item")) {
            StringBuilder sb = new StringBuilder();
            for (List<String> row : body) sb.append(row.get(0)).append(": ").append(row.get(1)).append('\n');
            return sb.toString().trim();
        }

        // other tables: header once, then one pipe-separated line per row
        StringBuilder sb = new StringBuilder("| " + String.join(" | ", header) + " |\n");
        for (List<String> row : body) sb.append("| ").append(String.join(" | ", row)).append(" |\n");
        return sb.toString().trim();
    }

    //combine all docs
    public List<Document> buildAllChunks(){

        List<Document> allChunks = new ArrayList<>();

        for(Resource resource : findPolicyFiles()){
            log.info("Working on file: {}", resource.getFilename());

            //read PDF
            List<Document> pages = readPdf(resource);
            log.info("Number pages in this PDF: {}", pages.size());

            //split the pages into chunks
            List<Document> pdfChunks = splitDocs(pages);
            log.info("PDF splitted into chunks: {}", pdfChunks.size());
            log.info("Average size of each chunk: {}", pdfChunks.stream().mapToInt(c -> c.getText().length()).average().orElse(0));
            allChunks.addAll(pdfChunks);

            //extract tables from pages of each PDF and convert each table as a new doc (chunk)
            List<Document> tableChunks = readTables(resource);
            log.info("No of tables extracted: {}", tableChunks.size());

            allChunks.addAll(tableChunks);
            log.info("Total Chunks for this PDF: {}", allChunks.size());
            log.info("---------------------------------------------------");
        }

        return allChunks;
    }


   /* @PostConstruct
    public void loadEmbeddings(){
        ingestOne("02_");
    }*/

    public void ingestAll(){

        Integer existing = jdbcTemplate.queryForObject("select count(*) from vector_store", Integer.class);
        if (existing != null && existing > 0) {
            log.info("Vector store already has {} rows, skipping ingestion", existing);
            return;
        }

        List<Document> allChunks = buildAllChunks();
        for(int i=0; i<allChunks.size(); i += 100){
            List<Document> batch = allChunks.subList(i, Math.min(i+100, allChunks.size()));
            vectorStore.add(batch);
            log.info("Added {} of {}", Math.min(i + 100, allChunks.size()), allChunks.size());
        }
    }

    public void ingestOne(String filePrefix) {
        List<Document> chunks = new ArrayList<>();

        for (Resource pdf : findPolicyFiles()) {
            if (!pdf.getFilename().startsWith(filePrefix)) continue;   // only the chosen file

            chunks.addAll(splitDocs(readPdf(pdf)));    // text chunks
            chunks.addAll(readTables(pdf));            // table chunks
        }

        log.info("Adding {} chunks to the vector store", chunks.size());
        vectorStore.add(chunks);
        log.info("Done");
    }


}
