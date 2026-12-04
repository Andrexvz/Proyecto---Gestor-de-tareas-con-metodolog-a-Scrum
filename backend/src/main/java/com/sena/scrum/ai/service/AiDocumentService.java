package com.sena.scrum.ai.service;

import com.sena.scrum.ai.provider.AiProviderException;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Safe document parser for TXT, MD, CSV, DOCX, XLSX, and PDF.
 * Treats all uploaded files as untrusted data: enforces size/extension limits,
 * disables XML External Entities (XXE), and strips control characters/scripts.
 */
@Slf4j
@Service
public class AiDocumentService {

    private static final long MAX_FILE_BYTES = 5L * 1024L * 1024L; // 5 MB
    private static final int MAX_ZIP_ENTRIES = 256;
    private static final int MAX_ENTRY_BYTES = 2 * 1024 * 1024;
    private static final int MAX_EXPANDED_BYTES = 12 * 1024 * 1024;
    private static final int MAX_EXTRACTED_CHARS = 18_000;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("txt", "md", "csv", "docx", "xlsx", "pdf");

    public ParsedDocument parseFile(MultipartFile file) throws AiProviderException {
        if (file == null || file.isEmpty()) {
            throw new AiProviderException("El archivo adjunto está vacío.", 400, "EMPTY_FILE");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new AiProviderException("El archivo excede el límite máximo permitido de 5 MB.", 400, "FILE_TOO_LARGE");
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "documento";
        String ext = getExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new AiProviderException(
                    "Formato no compatible ('." + ext + "'). Formatos permitidos: PDF, DOCX, TXT, MD, CSV y XLSX.",
                    400,
                    "UNSUPPORTED_FILE_TYPE"
            );
        }

        try {
            byte[] bytes;
            try (InputStream input = file.getInputStream()) {
                bytes = input.readNBytes((int) MAX_FILE_BYTES + 1);
            }
            if (bytes.length > MAX_FILE_BYTES) {
                throw new AiProviderException("El archivo excede el limite de 5 MB.", 413, "FILE_TOO_LARGE");
            }
            String rawText = switch (ext) {
                case "txt", "md", "csv" -> new String(bytes, StandardCharsets.UTF_8);
                case "docx" -> extractDocxText(bytes);
                case "xlsx" -> extractXlsxText(bytes);
                case "pdf" -> extractPdfTextBasic(bytes);
                default -> "";
            };

            String sanitized = sanitizeExtractedText(rawText);
            boolean truncated = sanitized.length() > MAX_EXTRACTED_CHARS;
            if (truncated) {
                sanitized = sanitized.substring(0, MAX_EXTRACTED_CHARS) + "\n[... contenido truncado por límite de seguridad ...]";
            }

            return ParsedDocument.builder()
                    .fileName(originalName.replaceAll("[^a-zA-Z0-9._\\- ]", "_"))
                    .extension(ext)
                    .sizeBytes(file.getSize())
                    .charCount(sanitized.length())
                    .truncated(truncated)
                    .extractedText(sanitized)
                    .build();
        } catch (AiProviderException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[AiDocumentService] Rejected malformed document ({})", e.getClass().getSimpleName());
            throw new AiProviderException("No se pudo leer el contenido del documento de forma segura.", 400, "FILE_PARSE_ERROR");
        }
    }

    /** Bound every entry, including entries not needed for text extraction. */
    private Map<String, byte[]> readOfficeArchive(byte[] bytes) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        int total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_ZIP_ENTRIES || !seen.add(entry.getName())) {
                    throw new AiProviderException("Archivo ZIP invalido o con demasiadas entradas.", 400, "ZIP_LIMIT_EXCEEDED");
                }
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int length;
                int expanded = 0;
                while ((length = zip.read(buffer)) != -1) {
                    expanded += length;
                    total += length;
                    if (expanded > MAX_ENTRY_BYTES || total > MAX_EXPANDED_BYTES) {
                        throw new AiProviderException("El contenido descomprimido excede el limite permitido.", 413, "ZIP_LIMIT_EXCEEDED");
                    }
                    data.write(buffer, 0, length);
                }
                String name = entry.getName();
                if (name.equals("word/document.xml") || name.equals("xl/sharedStrings.xml")
                        || name.matches("xl/worksheets/sheet[0-9]+\\.xml")) {
                    entries.put(name, data.toByteArray());
                }
                zip.closeEntry();
            }
        }
        if (count == 0) throw new IllegalArgumentException("Not an Office archive");
        return entries;
    }

    private String extractDocxText(byte[] bytes) throws Exception {
        byte[] xml = readOfficeArchive(bytes).get("word/document.xml");
        if (xml == null) throw new IllegalArgumentException("Missing document");
        Document doc = parseXmlSafely(new ByteArrayInputStream(xml));
        NodeList paragraphs = doc.getElementsByTagNameNS("*", "p");
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < paragraphs.getLength() && text.length() <= MAX_EXTRACTED_CHARS; i++) {
            text.append(paragraphs.item(i).getTextContent()).append("\n");
        }
        return text.toString();
    }

    private String extractXlsxText(byte[] bytes) throws Exception {
        Map<String, byte[]> entries = readOfficeArchive(bytes);
        List<String> sharedStrings = new ArrayList<>();
        if (entries.containsKey("xl/sharedStrings.xml")) {
            Document shared = parseXmlSafely(new ByteArrayInputStream(entries.get("xl/sharedStrings.xml")));
            NodeList strings = shared.getElementsByTagNameNS("*", "si");
            for (int i = 0; i < strings.getLength(); i++) sharedStrings.add(strings.item(i).getTextContent());
        }
        StringBuilder text = new StringBuilder();
        boolean foundSheet = false;
        for (var entry : entries.entrySet()) {
            if (!entry.getKey().startsWith("xl/worksheets/")) continue;
            foundSheet = true;
            Document sheet = parseXmlSafely(new ByteArrayInputStream(entry.getValue()));
            NodeList rows = sheet.getElementsByTagNameNS("*", "row");
            for (int r = 0; r < rows.getLength() && text.length() <= MAX_EXTRACTED_CHARS; r++) {
                NodeList cells = rows.item(r).getChildNodes();
                for (int c = 0; c < cells.getLength() && text.length() <= MAX_EXTRACTED_CHARS; c++) {
                    var cell = cells.item(c);
                    if (cell.getAttributes() == null) continue;
                    var type = cell.getAttributes().getNamedItem("t");
                    String value = cell.getTextContent().trim();
                    if (type != null && "s".equals(type.getNodeValue())) {
                        try { value = sharedStrings.get(Integer.parseInt(value)); }
                        catch (NumberFormatException | IndexOutOfBoundsException ignored) { value = ""; }
                    }
                    if (!value.isEmpty()) text.append(value).append(" | ");
                }
                text.append("\n");
            }
        }
        if (!foundSheet) throw new IllegalArgumentException("Missing worksheet");
        return text.toString();
    }

    private String extractPdfTextBasic(byte[] bytes) {
        // Lightweight safe PDF text extraction without executing embedded JS or actions
        String raw = new String(bytes, StandardCharsets.ISO_8859_1);
        if (!raw.startsWith("%PDF-")) {
            throw new IllegalArgumentException("Encabezado PDF inválido");
        }
        StringBuilder sb = new StringBuilder();
        Pattern tjPattern = Pattern.compile("\\(([^()\\\\]{2,300})\\)\\s*Tj");
        Matcher m = tjPattern.matcher(raw);
        while (m.find() && sb.length() < MAX_EXTRACTED_CHARS) {
            String segment = m.group(1).replaceAll("[^\\x20-\\x7E\\xA0-\\xFF]", " ").trim();
            if (!segment.isEmpty()) {
                sb.append(segment).append(" ");
            }
        }
        if (sb.length() < 20) {
            return "[PDF detectado. Si el PDF contiene texto escaneado como imagen o flujos comprimidos FlateDecode avanzados, exporta el texto a TXT/MD/DOCX para un análisis completo.]";
        }
        return sb.toString();
    }

    private Document parseXmlSafely(InputStream is) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        dbf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        dbf.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        return dbf.newDocumentBuilder().parse(new NonClosingInputStream(is));
    }

    private String sanitizeExtractedText(String text) {
        if (text == null) return "";
        return text
                .replace("\0", "")
                .replaceAll("<script[^>]*>[\\s\\S]*?</script>", "")
                .replaceAll("[\\p{Cntrl}&&[^\r\n\t]]", "")
                .trim();
    }

    private String getExtension(String name) {
        int idx = name.lastIndexOf('.');
        return idx >= 0 ? name.substring(idx + 1).toLowerCase(Locale.ROOT) : "";
    }

    private static class NonClosingInputStream extends InputStream {
        private final InputStream delegate;
        NonClosingInputStream(InputStream delegate) { this.delegate = delegate; }
        @Override public int read() throws java.io.IOException { return delegate.read(); }
        @Override public int read(byte[] b, int off, int len) throws java.io.IOException { return delegate.read(b, off, len); }
        @Override public void close() {}
    }

    @Data
    @Builder
    @AllArgsConstructor
    public static class ParsedDocument {
        private String fileName;
        private String extension;
        private long sizeBytes;
        private int charCount;
        private boolean truncated;
        private String extractedText;
    }
}
