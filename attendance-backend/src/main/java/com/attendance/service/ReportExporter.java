package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** FR-REP-03: CSV and PDF renderings of a class report. */
@Component
public class ReportExporter {
    private static final String[] HEADERS = {"Roll no", "Name", "Present", "Late", "Excused", "Absent", "Percentage", "Below minimum"};

    public byte[] csv(ClassReport r) {
        StringBuilder sb = new StringBuilder("\uFEFF");   // BOM so Excel reads UTF-8 names correctly
        sb.append(String.join(",", HEADERS)).append("\r\n");
        for (ReportRow row : r.rows()) {
            sb.append(cell(row.rollNo())).append(',').append(cell(row.name())).append(',')
              .append(row.present()).append(',').append(row.late()).append(',').append(row.excused()).append(',')
              .append(row.absent()).append(',').append(row.percentage() == null ? "" : fmt(row.percentage())).append(',')
              .append(row.belowMinimum() ? "YES" : "NO").append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] pdf(ClassReport r) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(doc, out);
            doc.open();
            Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font head = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 9);
            Font alert = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, new Color(180, 30, 30));

            doc.add(new Paragraph("Attendance report: " + r.classCode() + " " + r.className(), title));
            doc.add(new Paragraph(r.from() + " to " + r.to() + "  |  " + r.sessions() + " finalized sessions  |  minimum "
                    + fmt(r.minPercentage()) + "%", small));
            doc.add(new Paragraph(" "));

            PdfPTable t = new PdfPTable(new float[]{12, 30, 9, 9, 9, 9, 12, 10});
            t.setWidthPercentage(100);
            t.setHeaderRows(1);
            for (String h : HEADERS) {
                PdfPCell c = new PdfPCell(new Phrase(h, head));
                c.setBackgroundColor(new Color(40, 60, 90));
                c.setPadding(4);
                t.addCell(c);
            }
            for (ReportRow row : r.rows()) {
                Font f = row.belowMinimum() ? alert : body;
                add(t, row.rollNo(), f, Element.ALIGN_LEFT);
                add(t, row.name(), f, Element.ALIGN_LEFT);
                add(t, String.valueOf(row.present()), f, Element.ALIGN_CENTER);
                add(t, String.valueOf(row.late()), f, Element.ALIGN_CENTER);
                add(t, String.valueOf(row.excused()), f, Element.ALIGN_CENTER);
                add(t, String.valueOf(row.absent()), f, Element.ALIGN_CENTER);
                add(t, row.percentage() == null ? "-" : fmt(row.percentage()) + "%", f, Element.ALIGN_CENTER);
                add(t, row.belowMinimum() ? "YES" : "", f, Element.ALIGN_CENTER);
            }
            doc.add(t);
        } catch (DocumentException e) {
            throw new IllegalStateException("PDF generation failed.", e);
        } finally {
            if (doc.isOpen()) doc.close();
        }
        return out.toByteArray();
    }

    private static void add(PdfPTable t, String text, Font f, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, f));
        c.setHorizontalAlignment(align);
        c.setPadding(3);
        t.addCell(c);
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    /** Quotes the value and defuses spreadsheet formulas (CSV injection). */
    static String cell(String v) {
        if (v == null) return "";
        String s = v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
