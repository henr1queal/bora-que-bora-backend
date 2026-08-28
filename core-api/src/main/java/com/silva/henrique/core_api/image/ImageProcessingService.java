package com.silva.henrique.core_api.image;

import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/** Valida a imagem de verdade (decodifica os bytes, não confia em extensão/Content-Type) e gera as duas versões em WebP. */
@Service
public class ImageProcessingService {

    private static final int MAX_DIMENSION = 6000;
    private static final int THUMBNAIL_SIZE = 600;
    private static final int FULL_SIZE = 1600;

    public ProcessedImage process(byte[] original) {
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(original));
        } catch (IOException e) {
            throw new ResponseStatusException(BAD_REQUEST, "Não foi possível ler a imagem enviada.");
        }
        if (image == null) {
            throw new ResponseStatusException(BAD_REQUEST, "Arquivo enviado não é uma imagem válida.");
        }
        if (image.getWidth() > MAX_DIMENSION || image.getHeight() > MAX_DIMENSION) {
            throw new ResponseStatusException(BAD_REQUEST, "Imagem excede a dimensão máxima permitida.");
        }

        return new ProcessedImage(toWebp(image, FULL_SIZE), toWebp(image, THUMBNAIL_SIZE));
    }

    private byte[] toWebp(BufferedImage source, int targetSize) {
        try {
            BufferedImage resized = Thumbnails.of(source)
                    .size(targetSize, targetSize)
                    .keepAspectRatio(true)
                    .asBufferedImage();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(resized, "webp", out)) {
                throw new IllegalStateException("Nenhum encoder WebP disponível.");
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao converter imagem para WebP.", e);
        }
    }

    public record ProcessedImage(byte[] full, byte[] thumbnail) {
    }
}
