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

import java.io.ByteArrayOutputStream;
import java.io.IOException;

@Component
public class TicketPdfService {

    private static final PDFont HELVETICA = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDFont HELVETICA_BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    private final QrCodeService qrCodeService;

    public TicketPdfService(QrCodeService qrCodeService) {
        this.qrCodeService = qrCodeService;
    }

    public byte[] generate(TicketPdfData data) {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);

            byte[] qrPng = qrCodeService.generatePng(data.qrContent());
            PDImageXObject qrImage = PDImageXObject.createFromByteArray(document, qrPng, "qr");

            float margin = 50;
            float qrSize = 200;
            float y = page.getMediaBox().getHeight() - margin;

            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                y = writeLine(cs, HELVETICA_BOLD, 20, margin, y, data.eventName());
                y -= 25;
                y = writeLine(cs, HELVETICA, 12, margin, y, data.eventDateTime());
                y -= 20;
                y = writeLine(cs, HELVETICA, 12, margin, y, data.eventLocation());
                y -= 35;
                y = writeLine(cs, HELVETICA_BOLD, 14, margin, y,
                        data.ticketTypeName() + " — ingresso " + data.sequenceInOrder() + " de " + data.totalInOrder());
                y -= 20;
                y = writeLine(cs, HELVETICA, 12, margin, y, "Titular: " + data.holderName());
                y -= 30;

                cs.drawImage(qrImage, margin, y - qrSize, qrSize, qrSize);
                writeLine(cs, HELVETICA, 10, margin, y - qrSize - 20, "Código: " + data.code());
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao gerar PDF do ingresso", e);
        }
    }

    private float writeLine(PDPageContentStream cs, PDFont font, float fontSize, float x, float y, String text)
            throws IOException {
        cs.beginText();
        cs.setFont(font, fontSize);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
        return y;
    }
}
