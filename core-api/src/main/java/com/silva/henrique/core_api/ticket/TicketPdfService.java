package com.silva.henrique.core_api.ticket;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Ingresso em formato de voucher (mais estreito que A4), com dados da produtora e QR Code. */
@Component
public class TicketPdfService {

    private static final PDFont REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDFont BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final PDFont MONO = new PDType1Font(Standard14Fonts.FontName.COURIER_BOLD);

    private static final Color ACCENT = new Color(109, 40, 217);
    private static final Color CARD_BG = new Color(248, 247, 252);
    private static final Color BORDER = new Color(224, 220, 235);
    private static final Color LABEL_GRAY = new Color(120, 113, 137);
    private static final Color TEXT_DARK = new Color(30, 27, 38);

    private static final float PAGE_WIDTH = 320;
    private static final float MARGIN = 24;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN;

    private final QrCodeService qrCodeService;

    public TicketPdfService(QrCodeService qrCodeService) {
        this.qrCodeService = qrCodeService;
    }

    public byte[] generate(TicketPdfData data) {
        try (PDDocument document = new PDDocument()) {
            byte[] qrPng = qrCodeService.generatePng(data.qrContent());

            List<String> eventNameLines = wrap(data.eventName(), BOLD, 17, CONTENT_WIDTH - 32);
            List<InfoRow> infoRows = buildInfoRows(data);

            float headerHeight = 56 + (eventNameLines.size() - 1) * 22;
            float infoHeight = 20;
            for (InfoRow row : infoRows) {
                infoHeight += 12 + row.valueLines().size() * 15 + 12;
            }
            float qrSize = 170;
            float footerHeight = 68;
            float pageHeight = MARGIN * 2 + headerHeight + 24 + infoHeight + 24 + qrSize + footerHeight;

            PDPage page = new PDPage(new PDRectangle(PAGE_WIDTH, pageHeight));
            document.addPage(page);
            PDImageXObject qrImage = PDImageXObject.createFromByteArray(document, qrPng, "qr");

            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                float top = pageHeight - MARGIN;

                // Cabeçalho colorido com o nome do evento
                cs.setNonStrokingColor(ACCENT);
                cs.addRect(MARGIN, top - headerHeight, CONTENT_WIDTH, headerHeight);
                cs.fill();

                float y = top - 20;
                writeLine(cs, BOLD, 9, MARGIN + 16, y, "INGRESSO", Color.WHITE);
                y -= 22;
                for (String line : eventNameLines) {
                    writeLine(cs, BOLD, 17, MARGIN + 16, y, line, Color.WHITE);
                    y -= 22;
                }

                // Cartão com os dados do ingresso
                float cardTop = top - headerHeight - 24;
                cs.setNonStrokingColor(CARD_BG);
                cs.addRect(MARGIN, cardTop - infoHeight, CONTENT_WIDTH, infoHeight);
                cs.fill();
                cs.setStrokingColor(BORDER);
                cs.setLineWidth(1);
                cs.addRect(MARGIN, cardTop - infoHeight, CONTENT_WIDTH, infoHeight);
                cs.stroke();

                float rowY = cardTop - 16;
                for (InfoRow row : infoRows) {
                    rowY = writeLine(cs, BOLD, 8, MARGIN + 16, rowY, row.label(), LABEL_GRAY);
                    rowY -= 14;
                    for (String line : row.valueLines()) {
                        rowY = writeLine(cs, REGULAR, 12, MARGIN + 16, rowY, line, TEXT_DARK);
                        rowY -= 15;
                    }
                    rowY -= 12;
                }

                // Linha pontilhada separando os dados do QR Code (efeito de canhoto de ingresso)
                float dashY = cardTop - infoHeight - 12;
                cs.setStrokingColor(BORDER);
                cs.setLineWidth(1.2f);
                cs.setLineDashPattern(new float[] {4, 4}, 0);
                cs.moveTo(MARGIN, dashY);
                cs.lineTo(MARGIN + CONTENT_WIDTH, dashY);
                cs.stroke();
                cs.setLineDashPattern(new float[0], 0);

                float qrLabelY = dashY - 26;
                String qrLabel = "Ingresso " + data.sequenceInOrder() + " de " + data.totalInOrder();
                writeCentered(cs, BOLD, 11, qrLabelY, qrLabel, TEXT_DARK);

                float qrX = MARGIN + (CONTENT_WIDTH - qrSize) / 2;
                float qrY = qrLabelY - 16 - qrSize;
                cs.drawImage(qrImage, qrX, qrY, qrSize, qrSize);

                float codeY = qrY - 20;
                writeCentered(cs, MONO, 11, codeY, data.code(), TEXT_DARK);
                float noteY = codeY - 16;
                writeCentered(cs, REGULAR, 8, noteY, "Apresente este código (ou o QR acima) na entrada.", LABEL_GRAY);
                writeCentered(cs, REGULAR, 8, noteY - 18, "Bora que bora", LABEL_GRAY);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao gerar PDF do ingresso", e);
        }
    }

    private record InfoRow(String label, List<String> valueLines) {
    }

    private List<InfoRow> buildInfoRows(TicketPdfData data) throws IOException {
        List<InfoRow> rows = new ArrayList<>();
        float valueWidth = CONTENT_WIDTH - 32;
        rows.add(new InfoRow("DATA E HORA", wrap(data.eventDateTime(), REGULAR, 12, valueWidth)));
        rows.add(new InfoRow("LOCAL", wrap(data.eventLocation(), REGULAR, 12, valueWidth)));
        rows.add(new InfoRow("CLASSIFICAÇÃO INDICATIVA", wrap(data.ageRatingLabel(), REGULAR, 12, valueWidth)));
        rows.add(new InfoRow("TIPO DE INGRESSO", wrap(data.ticketTypeName(), REGULAR, 12, valueWidth)));
        rows.add(new InfoRow("TITULAR", wrap(data.holderName(), REGULAR, 12, valueWidth)));

        String producer = data.companyName() != null ? data.companyName() : "—";
        String document = formatDocument(data.companyDocument());
        if (document != null) {
            producer = producer + " · CNPJ " + document;
        }
        rows.add(new InfoRow("PRODUTORA", wrap(producer, REGULAR, 12, valueWidth)));
        return rows;
    }

    /**
     * Só é chamado com documento de PRODUTORA (nunca de comprador) — desde que CNPJ passou a ser
     * obrigatório pra empresa (ver CompanyInput.OnCreate), sempre formata como CNPJ. "." no lugar de
     * "\d" no regex de propósito, pra aceitar letras nas 12 primeiras posições do novo formato
     * alfanumérico. Documento de empresa antiga fora do formato (nula/CPF, de antes dessa exigência)
     * cai no fallback de mostrar cru, sem quebrar.
     */
    private static String formatDocument(String document) {
        if (document == null || document.isBlank()) {
            return null;
        }
        String normalized = document.replaceAll("[.\\-/\\s]", "").toUpperCase();
        if (normalized.length() == 14) {
            return normalized.replaceFirst("(.{2})(.{3})(.{3})(.{4})(.{2})", "$1.$2.$3/$4-$5");
        }
        return document;
    }

    private List<String> wrap(String text, PDFont font, float fontSize, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) {
            lines.add("—");
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (font.getStringWidth(candidate) / 1000 * fontSize > maxWidth && !current.isEmpty()) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    private float writeLine(PDPageContentStream cs, PDFont font, float fontSize, float x, float y, String text,
                             Color color) throws IOException {
        cs.setNonStrokingColor(color);
        cs.beginText();
        cs.setFont(font, fontSize);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
        return y;
    }

    private void writeCentered(PDPageContentStream cs, PDFont font, float fontSize, float y, String text, Color color)
            throws IOException {
        float textWidth = font.getStringWidth(text) / 1000 * fontSize;
        float x = MARGIN + (CONTENT_WIDTH - textWidth) / 2;
        writeLine(cs, font, fontSize, x, y, text, color);
    }
}
