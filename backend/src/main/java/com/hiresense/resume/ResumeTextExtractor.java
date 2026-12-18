package com.hiresense.resume;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/** Extracts plain text from PDF and DOCX uploads after verifying their magic bytes. */
@Component
public class ResumeTextExtractor {
    public static final long MAX_TEXT_CHARS = 80_000;

    public enum FileType { PDF, DOCX }

    public FileType detect(byte[] bytes) {
        if (bytes == null || bytes.length < 4) return null;
        if (bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F') return FileType.PDF;
        if (bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4) return FileType.DOCX;
        return null;
    }

    public String extract(byte[] bytes, FileType type) throws ResumeExtractionException {
        try {
            String text = type == FileType.PDF ? extractPdf(bytes) : extractDocx(bytes);
            // Drop control characters except newline and tab; they can confuse parsers.
            text = text.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", " ").replaceAll("[ \\t]+", " ").trim();
            if (text.length() > MAX_TEXT_CHARS) {
                text = text.substring(0, (int) MAX_TEXT_CHARS);
            }
            return text;
        } catch (ResumeExtractionException e) {
            throw e;
        } catch (Exception e) {
            throw new ResumeExtractionException("Could not read the document. Make sure it is not corrupted or password protected.");
        }
    }

    private String extractPdf(byte[] bytes) throws Exception {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            if (doc.isEncrypted()) {
                throw new ResumeExtractionException("Password protected PDFs are not supported. Upload an unlocked copy.");
            }
            if (doc.getNumberOfPages() > 12) {
                throw new ResumeExtractionException("Resume PDF must have 12 pages or fewer.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(doc);
            if (text == null || text.replaceAll("\\s", "").length() < 40) {
                throw new ResumeExtractionException("No selectable text was found in the PDF. Scanned images are not supported; export your resume as a text PDF or DOCX.");
            }
            return text;
        }
    }

    private String extractDocx(byte[] bytes) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder sb = new StringBuilder();
            try (XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
                sb.append(extractor.getText());
            }
            // Word extractor covers paragraphs; tables are also appended to keep skills tables.
            for (XWPFTable table : doc.getTables()) {
                for (XWPFTableRow row : table.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        sb.append(' ').append(cell.getText());
                    }
                    sb.append('\n');
                }
            }
            String text = sb.toString();
            if (text.replaceAll("\\s", "").length() < 20) {
                throw new ResumeExtractionException("The DOCX file appears to be empty.");
            }
            return text;
        }
    }

    public String decodeFallback(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static class ResumeExtractionException extends Exception {
        public ResumeExtractionException(String message) {
            super(message);
        }
    }
}
