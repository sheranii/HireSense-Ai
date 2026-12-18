package com.hiresense.resume;

import com.hiresense.skill.Skill;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumeTest {
    private final ResumeTextExtractor extractor = new ResumeTextExtractor();
    private final ResumeFallback fallback = new ResumeFallback();

    private static final List<Skill> TAXONOMY = List.of(
            new Skill("Java", "Backend", "java 21"),
            new Skill("Spring Boot", "Backend", "spring"),
            new Skill("PostgreSQL", "Database", "postgres"),
            new Skill("Docker", "DevOps", ""),
            new Skill("Kubernetes", "DevOps", "k8s"),
            new Skill("React", "Frontend", "reactjs"));

    private static final String RESUME_TEXT = """
            Jane Doe
            jane.doe@example.com | +49 123 456789 | github.com/janedoe

            SUMMARY
            Backend engineer focused on reliable APIs and clean data models.

            SKILLS
            Java, Spring Boot, PostgreSQL, REST APIs, Docker

            EXPERIENCE
            Backend Engineer, Acme GmbH
            - Built REST APIs in Java and Spring Boot for a payments platform
            - Reduced query latency by 40 percent with PostgreSQL indexing

            PROJECTS
            Resume Matcher
            A service that compares resumes with job descriptions using TensorFlow and Python.

            EDUCATION
            BSc Computer Science, Technical University

            CERTIFICATIONS
            AWS Certified Cloud Practitioner
            """;

    private byte[] pdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                cs.newLineAtOffset(40, 750);
                for (String line : text.split("\n")) {
                    cs.showText(line.replaceAll("[^\\x20-\\x7E]", "").isEmpty() ? " " : line.replaceAll("[^\\x20-\\x7E]", ""));
                    cs.newLineAtOffset(0, -12);
                }
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] docx(String text) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String line : text.split("\n")) doc.createParagraph().createRun().setText(line);
            doc.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void detectsPdfAndDocxByMagicBytes() throws Exception {
        byte[] pdfBytes = pdf("Hello resume");
        byte[] docxBytes = docx("Hello resume");
        assertThat(extractor.detect(pdfBytes)).isEqualTo(ResumeTextExtractor.FileType.PDF);
        assertThat(extractor.detect(docxBytes)).isEqualTo(ResumeTextExtractor.FileType.DOCX);
        assertThat(extractor.detect("plain text".getBytes())).isNull();
        assertThat(extractor.detect(new byte[]{1, 2})).isNull();
    }

    @Test
    void extractsTextFromPdfAndDocx() throws Exception {
        String pdfText = extractor.extract(pdf(RESUME_TEXT), ResumeTextExtractor.FileType.PDF);
        String docxText = extractor.extract(docx(RESUME_TEXT), ResumeTextExtractor.FileType.DOCX);
        assertThat(pdfText).contains("Spring Boot").contains("jane.doe@example.com");
        assertThat(docxText).contains("Spring Boot").contains("PostgreSQL");
    }

    @Test
    void rejectsCorruptedOrEmptyDocuments() {
        assertThatThrownBy(() -> extractor.extract("not a pdf".getBytes(), ResumeTextExtractor.FileType.PDF))
                .isInstanceOf(ResumeTextExtractor.ResumeExtractionException.class);
        assertThatThrownBy(() -> extractor.extract(new byte[]{'%', 'P', 'D', 'F', 0, 1}, ResumeTextExtractor.FileType.PDF))
                .isInstanceOf(ResumeTextExtractor.ResumeExtractionException.class);
    }

    @Test
    void fallbackParserExtractsStructuredSections() {
        Map<String, Object> parsed = fallback.parse(RESUME_TEXT, TAXONOMY);
        assertThat(parsed.get("engine")).isEqualTo("fallback");
        @SuppressWarnings("unchecked")
        Map<String, Object> contact = (Map<String, Object>) parsed.get("contact");
        assertThat(contact.get("email")).isEqualTo("jane.doe@example.com");
        assertThat((List<?>) parsed.get("skills")).asList().contains("Java", "Spring Boot", "PostgreSQL", "Docker");
        assertThat((List<?>) parsed.get("education")).isNotEmpty();
        assertThat((List<?>) parsed.get("experience")).isNotEmpty();
        assertThat((List<?>) parsed.get("projects")).isNotEmpty();
        assertThat((List<?>) parsed.get("certifications")).asList().contains("AWS Certified Cloud Practitioner");
        assertThat(parsed.get("summary")).isNotNull();
    }

    @Test
    void skillExtractionRespectsWordBoundaries() {
        Set<String> found = fallback.extractSkills("I like JavaScript and TypeScript, not Javanese.", TAXONOMY);
        assertThat(found).doesNotContain("Java");
        Set<String> found2 = fallback.extractSkills("Strong Java and React skills, postgres experience.", TAXONOMY);
        assertThat(found2).contains("Java", "React", "PostgreSQL");
    }

    @Test
    void fallbackAnalyzerProducesBoundedScoreAndActionableRecommendations() {
        Map<String, Object> result = fallback.analyze(RESUME_TEXT,
                "Backend role requiring Java, Spring Boot, PostgreSQL and Kubernetes.", TAXONOMY);
        int score = ((Number) result.get("ats_score")).intValue();
        assertThat(score).isBetween(0, 100).isGreaterThan(40);
        @SuppressWarnings("unchecked")
        Map<String, Object> breakdown = (Map<String, Object>) result.get("breakdown");
        assertThat(breakdown).containsKeys("structure", "keywords", "completeness", "readability", "formatting", "skill_alignment");
        assertThat(breakdown).containsEntry("engine", "fallback");
        int sum = breakdown.entrySet().stream().filter(e -> e.getValue() instanceof Map<?, ?>)
                .mapToInt(e -> ((Number) ((Map<?, ?>) e.getValue()).get("score")).intValue()).sum();
        assertThat(sum).isEqualTo(score);
        assertThat((List<?>) result.get("recommendations")).isNotEmpty();
        assertThat(result.toString()).containsIgnoringCase("Kubernetes");
    }
}
