package com.hiresense.resume;

import com.hiresense.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic, dependency-free fallbacks used when the AI service is
 * unreachable. They are intentionally conservative and clearly labelled.
 */
@Component
public class ResumeFallback {
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(\\+?\\d[\\d\\s().-]{7,}\\d)");
    private static final Pattern LINK = Pattern.compile("(https?://[^\\s,;]+|(?:www\\.)?linkedin\\.com/[^\\s,;]+|(?:www\\.)?github\\.com/[^\\s,;]+)");

    public Map<String, Object> parse(String text, List<Skill> taxonomy) {
        String[] lines = text.split("\\R");
        Map<String, List<String>> sections = splitSections(lines);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("engine", "fallback");

        Map<String, Object> contact = new LinkedHashMap<>();
        Matcher em = EMAIL.matcher(text);
        contact.put("email", em.find() ? em.group() : null);
        Matcher ph = PHONE.matcher(text);
        contact.put("phone", ph.find() ? ph.group().trim() : null);
        Set<String> links = new LinkedHashSet<>();
        Matcher lm = LINK.matcher(text);
        while (lm.find() && links.size() < 5) links.add(lm.group());
        contact.put("links", new ArrayList<>(links));
        result.put("contact", contact);

        result.put("summary", firstNonEmpty(sections.get("summary"), 2));
        result.put("skills", new ArrayList<>(extractSkills(text, taxonomy)));

        List<Map<String, Object>> education = new ArrayList<>();
        for (String line : limited(sections.get("education"), 6)) {
            education.add(item("institution", line, "details", ""));
        }
        result.put("education", education);

        List<Map<String, Object>> experience = new ArrayList<>();
        for (String entry : limited(splitEntries(sections.get("experience")), 6)) {
            String[] parts = entry.split("\\n", 2);
            experience.add(item("title", parts[0].trim(), "company", parts.length > 1 ? parts[1].trim() : ""));
        }
        result.put("experience", experience);

        List<Map<String, Object>> projects = new ArrayList<>();
        for (String entry : limited(splitEntries(sections.get("projects")), 6)) {
            String[] parts = entry.split("\\n", 2);
            projects.add(item("name", parts[0].trim(), "description", parts.length > 1 ? parts[1].trim() : ""));
        }
        result.put("projects", projects);

        result.put("certifications", new ArrayList<>(limited(sections.get("certifications"), 8)));
        result.put("achievements", new ArrayList<>(limited(sections.get("achievements"), 8)));
        return result;
    }

    public Map<String, Object> analyze(String text, String jobDescription, List<Skill> taxonomy) {
        String lower = text.toLowerCase(Locale.ROOT);
        String[] lines = text.split("\\R");
        int words = text.trim().isEmpty() ? 0 : text.trim().split("\\s+").length;

        Map<String, List<String>> sections = splitSections(lines);
        int presentSections = 0;
        String[] expected = {"summary", "skills", "education", "experience", "projects"};
        List<String> sectionNotes = new ArrayList<>();
        for (String s : expected) {
            if (sections.containsKey(s)) {
                presentSections++;
            } else {
                sectionNotes.add("No clear '" + s + "' section heading was detected.");
            }
        }
        int structure = Math.round(20f * presentSections / expected.length);

        Set<String> foundSkills = extractSkills(text, taxonomy);
        int keywordScore = Math.min(20, foundSkills.size() * 2);
        List<String> keywordNotes = new ArrayList<>();
        if (foundSkills.size() < 5) keywordNotes.add("Few recognised technical skills were found.");
        else keywordNotes.add(foundSkills.size() + " recognised technical skills detected.");

        int readability = 10;
        List<String> readabilityNotes = new ArrayList<>();
        if (words < 250) { readability = 5; readabilityNotes.add("Resume is short (" + words + " words). Aim for 400-800 words."); }
        else if (words > 1100) { readability = 7; readabilityNotes.add("Resume is long (" + words + " words). Trim to the most relevant experience."); }
        else readabilityNotes.add("Length is within a typical one to two page range (" + words + " words).");
        long bulletLines = java.util.Arrays.stream(lines).filter(l -> l.trim().matches("^[-•*▪◦]\\s+.*")).count();
        if (bulletLines >= 3) readability = Math.min(15, readability + 5);
        else readabilityNotes.add("Add bullet points for achievements to improve scanning.");

        int formatting = 15;
        List<String> formattingNotes = new ArrayList<>();
        if (text.contains("|") && text.split("\\|").length > 15) {
            formatting = 11;
            formattingNotes.add("Many table-like lines detected. Simple single-column layouts parse more reliably.");
        }
        if (text.contains("\uFFFD") || text.contains("??")) {
            formatting = Math.min(formatting, 10);
            formattingNotes.add("Some characters may not have been extracted correctly.");
        }
        if (formattingNotes.isEmpty()) formattingNotes.add("Plain text extraction looks clean.");

        int alignmentScore = 10;
        List<String> alignmentNotes = new ArrayList<>();
        if (jobDescription != null && !jobDescription.isBlank()) {
            Set<String> jobSkills = extractSkills(jobDescription, taxonomy);
            if (jobSkills.isEmpty()) {
                alignmentScore = 5;
                alignmentNotes.add("No skills were recognised in the job description.");
            } else {
                long overlap = jobSkills.stream().filter(s -> lower.contains(s.toLowerCase(Locale.ROOT))).count();
                alignmentScore = Math.round(20f * overlap / jobSkills.size());
                alignmentNotes.add(overlap + " of " + jobSkills.size() + " skills from the job description appear in the resume.");
                for (String js : jobSkills) {
                    if (!lower.contains(js.toLowerCase(Locale.ROOT))) alignmentNotes.add("Missing job skill: " + js);
                }
            }
        } else {
            alignmentScore = 10;
            alignmentNotes.add("No target job selected. Select a job for a skill alignment score.");
        }

        Map<String, Object> breakdown = new LinkedHashMap<>();
        breakdown.put("engine", "fallback");
        breakdown.put("structure", dim("Resume structure", structure, 20, sectionNotes.isEmpty() ? List.of("All core sections detected.") : sectionNotes));
        breakdown.put("keywords", dim("Relevant keywords", keywordScore, 20, keywordNotes));
        breakdown.put("completeness", dim("Section completeness", Math.round(10f * presentSections / expected.length), 10, sectionNotes.isEmpty() ? List.of("Core sections complete.") : sectionNotes));
        breakdown.put("readability", dim("Readability", readability, 15, readabilityNotes));
        breakdown.put("formatting", dim("Formatting compatibility", formatting, 15, formattingNotes));
        breakdown.put("skill_alignment", dim("Job skill alignment", alignmentScore, jobDescription == null || jobDescription.isBlank() ? 20 : 20, alignmentNotes));

        int total = Math.min(100, structure + keywordScore + Math.round(10f * presentSections / expected.length) + readability + formatting + alignmentScore);

        List<Map<String, Object>> recommendations = new ArrayList<>();
        if (presentSections < expected.length) {
            recommendations.add(rec("Add missing section headings", "Use clear headings such as Skills, Experience, Education and Projects.", "HIGH"));
        }
        if (foundSkills.size() < 6) {
            recommendations.add(rec("List more concrete technical skills", "Name the languages, frameworks, databases and tools you actually used.", "HIGH"));
        }
        if (bulletLines < 3) {
            recommendations.add(rec("Use achievement bullet points", "Start bullets with action verbs and include measurable results.", "MEDIUM"));
        }
        if (jobDescription != null && alignmentScore < 15) {
            recommendations.add(rec("Highlight job-relevant skills", "Show the skills requested by the job in your summary, skills and project descriptions.", "HIGH"));
        }
        recommendations.add(rec("Save as a single-column layout", "Simple layouts with standard headings extract more reliably.", "LOW"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("engine", "fallback");
        out.put("ats_score", total);
        out.put("breakdown", breakdown);
        out.put("recommendations", recommendations);
        return out;
    }

    public Set<String> extractSkills(String text, List<Skill> taxonomy) {
        String lower = text.toLowerCase(Locale.ROOT);
        Set<String> found = new LinkedHashSet<>();
        for (Skill skill : taxonomy) {
            List<String> candidates = new ArrayList<>();
            candidates.add(skill.name);
            if (skill.aliases != null && !skill.aliases.isBlank()) {
                for (String a : skill.aliases.split("\\|")) if (!a.isBlank()) candidates.add(a.trim());
            }
            for (String c : candidates) {
                if (containsSkill(lower, c.toLowerCase(Locale.ROOT))) {
                    found.add(skill.name);
                    break;
                }
            }
        }
        return found;
    }

    private boolean containsSkill(String lowerText, String needle) {
        // Word-boundary match so "java" does not match "javascript".
        return Pattern.compile("(?<![a-z0-9+#])" + Pattern.quote(needle) + "(?![a-z0-9+#])").matcher(lowerText).find();
    }

    private Map<String, List<String>> splitSections(String[] lines) {
        Map<String, List<String>> sections = new LinkedHashMap<>();
        String current = "header";
        for (String raw : lines) {
            String line = raw.trim();
            String heading = headingOf(line);
            if (heading != null) {
                current = heading;
                sections.computeIfAbsent(current, k -> new ArrayList<>());
                String rest = line.replaceFirst("(?i)^[^:]*:?\\s*", "");
                if (!line.equalsIgnoreCase(heading) && !rest.isBlank() && !line.matches("(?i)^[A-Z &]+$")) {
                    sections.get(current).add(line);
                }
                continue;
            }
            if (!line.isEmpty()) {
                sections.computeIfAbsent(current, k -> new ArrayList<>()).add(line);
            }
        }
        return sections;
    }

    private String headingOf(String line) {
        String plain = line.replaceAll("^[#*>\\-•\\s]+", "").replaceAll("[:\\s]+$", "").trim();
        if (plain.isEmpty() || plain.length() > 45) return null;
        String k = plain.toLowerCase(Locale.ROOT);
        if (k.matches("(professional |work |relevant )?(experience|employment( history)?)")) return "experience";
        if (k.matches("(education|academic background|qualifications)")) return "education";
        if (k.matches("(projects?|personal projects?|key projects?)")) return "projects";
        if (k.matches("(skills?|technical skills?|core skills?|technologies)")) return "skills";
        if (k.matches("(summary|professional summary|profile|objective|about( me)?)")) return "summary";
        if (k.matches("(certifications?|licenses?|courses?)")) return "certifications";
        if (k.matches("(achievements?|awards?|honors?|accomplishments?)")) return "achievements";
        return null;
    }

    private List<String> splitEntries(List<String> lines) {
        if (lines == null) return List.of();
        // Group lines into entries: a line without a leading bullet starts a new entry.
        List<String> entries = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : lines) {
            boolean bullet = line.trim().matches("^[-•*▪◦]\\s+.*");
            if (!bullet && current.length() > 0 && !line.trim().isEmpty()) {
                entries.add(current.toString().trim());
                current.setLength(0);
            }
            if (current.length() > 0) current.append('\n');
            current.append(line);
        }
        if (current.length() > 0) entries.add(current.toString().trim());
        return entries;
    }

    private List<String> limited(List<String> lines, int max) {
        if (lines == null) return List.of();
        return lines.stream().filter(l -> !l.isBlank()).limit(max).toList();
    }

    private String firstNonEmpty(List<String> lines, int maxLines) {
        if (lines == null || lines.isEmpty()) return null;
        return String.join(" ", lines.subList(0, Math.min(maxLines, lines.size())));
    }

    private Map<String, Object> item(String k1, String v1, String k2, String v2) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(k1, v1);
        m.put(k2, v2);
        return m;
    }

    private Map<String, Object> dim(String label, int score, int max, List<String> notes) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("label", label);
        m.put("score", score);
        m.put("max", max);
        m.put("notes", notes);
        return m;
    }

    private Map<String, Object> rec(String title, String detail, String priority) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", title);
        m.put("detail", detail);
        m.put("priority", priority);
        return m;
    }
}
