package com.attendance.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Minimal .xlsx writer with no third-party library: text and number cells, a few fixed styles, column widths
 * and a frozen header. Text is stored as plain strings (never formulas), so a student name that starts with
 * "=" cannot run as a formula in Excel.
 */
public final class XlsxWriter {
    public static final int DEFAULT = 0, TITLE = 1, HEADER = 2, PRESENT = 3, ABSENT = 4, LATE = 5, EXCUSED = 6, LABEL = 7, CELL = 8;

    public record Cell(Object value, int style) {}

    public static Cell text(String value, int style) { return new Cell(value == null ? "" : value, style); }
    public static Cell number(Number value, int style) { return new Cell(value, style); }

    public static final class Sheet {
        private final String name;
        private final List<List<Cell>> rows = new ArrayList<>();
        private double[] widths = new double[0];
        private int frozenRows = 0;

        public Sheet(String name) { this.name = name; }
        public Sheet widths(double... w) { this.widths = w; return this; }
        public Sheet freezeAfterRow(int rowCount) { this.frozenRows = rowCount; return this; }
        public Sheet row(Cell... cells) { rows.add(Arrays.asList(cells)); return this; }
        public Sheet blank() { rows.add(List.of()); return this; }
        public int rowCount() { return rows.size(); }
    }

    private XlsxWriter() {}

    public static byte[] write(List<Sheet> sheets) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            put(zip, "[Content_Types].xml", contentTypes(sheets.size()));
            put(zip, "_rels/.rels", rootRels());
            put(zip, "xl/workbook.xml", workbook(sheets));
            put(zip, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size()));
            put(zip, "xl/styles.xml", styles());
            for (int i = 0; i < sheets.size(); i++) put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", worksheet(sheets.get(i), i == 0));
        }
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static final String HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";

    private static String contentTypes(int n) {
        StringBuilder sb = new StringBuilder(HEAD)
                .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
                .append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 1; i <= n; i++)
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i).append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        return sb.append("</Types>").toString();
    }

    private static String rootRels() {
        return HEAD + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"" + REL + "/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>";
    }

    private static String workbook(List<Sheet> sheets) {
        StringBuilder sb = new StringBuilder(HEAD).append("<workbook xmlns=\"").append(NS).append("\" xmlns:r=\"").append(REL).append("\"><sheets>");
        for (int i = 0; i < sheets.size(); i++)
            sb.append("<sheet name=\"").append(esc(sheetName(sheets.get(i).name))).append("\" sheetId=\"").append(i + 1).append("\" r:id=\"rId").append(i + 1).append("\"/>");
        return sb.append("</sheets></workbook>").toString();
    }

    private static String workbookRels(int n) {
        StringBuilder sb = new StringBuilder(HEAD).append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 1; i <= n; i++)
            sb.append("<Relationship Id=\"rId").append(i).append("\" Type=\"").append(REL).append("/worksheet\" Target=\"worksheets/sheet").append(i).append(".xml\"/>");
        sb.append("<Relationship Id=\"rId").append(n + 1).append("\" Type=\"").append(REL).append("/styles\" Target=\"styles.xml\"/>");
        return sb.append("</Relationships>").toString();
    }

    private static String fill(String rgb) {
        return "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"" + rgb + "\"/><bgColor indexed=\"64\"/></patternFill></fill>";
    }

    private static String xf(int font, int fill, int border) {
        return "<xf numFmtId=\"0\" fontId=\"" + font + "\" fillId=\"" + fill + "\" borderId=\"" + border + "\" xfId=\"0\""
                + (font > 0 ? " applyFont=\"1\"" : "") + (fill > 0 ? " applyFill=\"1\"" : "") + (border > 0 ? " applyBorder=\"1\"" : "") + "/>";
    }

    /** Style ids: 0 default, 1 title, 2 header, 3 present, 4 absent, 5 late, 6 excused, 7 label, 8 bordered cell. */
    private static String styles() {
        String border = "<border><left style=\"thin\"><color rgb=\"FFBFBFBF\"/></left><right style=\"thin\"><color rgb=\"FFBFBFBF\"/></right>"
                + "<top style=\"thin\"><color rgb=\"FFBFBFBF\"/></top><bottom style=\"thin\"><color rgb=\"FFBFBFBF\"/></bottom><diagonal/></border>";
        return HEAD + "<styleSheet xmlns=\"" + NS + "\">"
                + "<fonts count=\"4\">"
                + "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"14\"/><color rgb=\"FF1F2A1F\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
                + "<fills count=\"7\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>"
                + fill("FF3E5A3F") + fill("FFDDEBDD") + fill("FFF6DAD5") + fill("FFF1E7D0") + fill("FFE4E4CC") + "</fills>"
                + "<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border>" + border + "</borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"9\">" + xf(0, 0, 0) + xf(1, 0, 0) + xf(2, 2, 1) + xf(0, 3, 1) + xf(0, 4, 1) + xf(0, 5, 1) + xf(0, 6, 1) + xf(3, 0, 0) + xf(0, 0, 1) + "</cellXfs>"
                + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>";
    }

    private static String worksheet(Sheet sheet, boolean selected) {
        StringBuilder sb = new StringBuilder(HEAD).append("<worksheet xmlns=\"").append(NS).append("\"><sheetViews><sheetView workbookViewId=\"0\"")
                .append(selected ? " tabSelected=\"1\"" : "").append(">");
        if (sheet.frozenRows > 0)
            sb.append("<pane ySplit=\"").append(sheet.frozenRows).append("\" topLeftCell=\"A").append(sheet.frozenRows + 1).append("\" activePane=\"bottomLeft\" state=\"frozen\"/>");
        sb.append("</sheetView></sheetViews>");
        if (sheet.widths.length > 0) {
            sb.append("<cols>");
            for (int i = 0; i < sheet.widths.length; i++)
                sb.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1).append("\" width=\"").append(sheet.widths[i]).append("\" customWidth=\"1\"/>");
            sb.append("</cols>");
        }
        sb.append("<sheetData>");
        for (int r = 0; r < sheet.rows.size(); r++) {
            List<Cell> cells = sheet.rows.get(r);
            if (cells.isEmpty()) continue;
            sb.append("<row r=\"").append(r + 1).append("\">");
            for (int c = 0; c < cells.size(); c++) {
                Cell cell = cells.get(c);
                if (cell == null) continue;
                String ref = column(c) + (r + 1);
                if (cell.value() instanceof Number n) {
                    sb.append("<c r=\"").append(ref).append("\" s=\"").append(cell.style()).append("\"><v>").append(n).append("</v></c>");
                } else {
                    sb.append("<c r=\"").append(ref).append("\" s=\"").append(cell.style()).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                      .append(esc(String.valueOf(cell.value()))).append("</t></is></c>");
                }
            }
            sb.append("</row>");
        }
        return sb.append("</sheetData></worksheet>").toString();
    }

    static String column(int index) {
        StringBuilder sb = new StringBuilder();
        for (int n = index + 1; n > 0; n = (n - 1) / 26) sb.insert(0, (char) ('A' + (n - 1) % 26));
        return sb.toString();
    }

    /** Excel limits: 31 characters, none of [ ] : * ? / \ */
    static String sheetName(String raw) {
        String s = raw.replaceAll("[\\[\\]:*?/\\\\]", " ").trim();
        if (s.isEmpty()) s = "Sheet";
        return s.length() > 31 ? s.substring(0, 31) : s;
    }

    /** Escapes XML and drops characters that are not allowed in XML 1.0. */
    static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                default -> {
                    boolean ok = ch == '\t' || ch == '\n' || ch == '\r' || (ch >= 0x20 && ch <= 0xD7FF) || (ch >= 0xE000 && ch <= 0xFFFD)
                            || Character.isSurrogate(ch);
                    if (ok) sb.append(ch);
                }
            }
        }
        return sb.toString();
    }
}
