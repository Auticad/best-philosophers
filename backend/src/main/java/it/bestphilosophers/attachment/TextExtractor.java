package it.bestphilosophers.attachment;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.StringJoiner;

import it.bestphilosophers.common.ApiException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;

/** Riconosce il tipo dal contenuto, non dal nome, ed estrae il testo. */
final class TextExtractor {

    enum Type { PDF, DOCX, IMMAGINE }

    private static final int MAX_PAGES = 200;

    private TextExtractor() {
    }

    static Type typeOf(byte[] b) {
        if (starts(b, '%', 'P', 'D', 'F')) {
            return Type.PDF;
        }
        if (starts(b, 'P', 'K', 3, 4)) {
            return Type.DOCX;
        }
        if (starts(b, 0x89, 'P', 'N', 'G') || starts(b, 0xFF, 0xD8, 0xFF)) {
            return Type.IMMAGINE;
        }
        throw ApiException.badRequest("Formato non supportato: puoi allegare PDF, DOCX, PNG o JPG.");
    }

    static String mime(byte[] b) {
        return starts(b, 0x89, 'P') ? "image/png" : "image/jpeg";
    }

    static String text(Type type, byte[] b) {
        try {
            String t = clean(type == Type.PDF ? pdf(b) : docx(b));
            if (t.length() < 20) {
                throw ApiException.badRequest(type == Type.PDF
                        ? "Questo PDF contiene solo immagini. Salva la pagina come PNG e allega quella."
                        : "Il documento non contiene testo.");
            }
            return t;
        } catch (IOException | IllegalArgumentException | org.apache.poi.ooxml.POIXMLException | org.apache.poi.openxml4j.exceptions.OpenXML4JRuntimeException e) {
            throw ApiException.badRequest("File non leggibile: potrebbe essere danneggiato o protetto da password.");
        }
    }

    private static String pdf(byte[] b) throws IOException {
        try (PDDocument d = Loader.loadPDF(b)) {
            PDFTextStripper s = new PDFTextStripper();
            s.setEndPage(MAX_PAGES);
            s.setParagraphEnd("\n\n");
            return s.getText(d);
        }
    }

    private static String docx(byte[] b) throws IOException {
        StringJoiner out = new StringJoiner("\n\n");
        try (XWPFDocument d = new XWPFDocument(new ByteArrayInputStream(b))) {
            for (IBodyElement e : d.getBodyElements()) {
                if (e instanceof XWPFParagraph p && !p.getText().isBlank()) {
                    out.add(p.getText());
                } else if (e instanceof XWPFTable t) {
                    out.add(t.getText());
                }
            }
        }
        return out.toString();
    }

    static String clean(String s) {
        return s.replace("\r", "").replace("\u0000", "").replace('\u00a0', ' ').replaceAll("[ \\t]+", " ").replaceAll(" ?\\n ?", "\n")
                .replaceAll("\\n{3,}", "\n\n").strip();
    }

    private static boolean starts(byte[] b, int... head) {
        if (b.length < head.length) {
            return false;
        }
        for (int i = 0; i < head.length; i++) {
            if ((b[i] & 0xFF) != head[i]) {
                return false;
            }
        }
        return true;
    }
}
