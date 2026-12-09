package com.gestionesteticaintegral.support.fixtures;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import javax.imageio.ImageIO;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;

/**
 * Comprobantes sintéticos, sin datos personales, para probar la validación de contenido.
 * PNG, JPEG y PDF se generan con los mismos lectores/escritores que usa la aplicación; los WebP
 * (con pérdida, sin pérdida y con transparencia) son archivos de 48x32 px generados con libwebp.
 */
public final class TransferProofSamples {
    private TransferProofSamples() { }

    public static byte[] png() {
        return image("png", BufferedImage.TYPE_INT_RGB);
    }

    public static byte[] jpeg() {
        return image("jpeg", BufferedImage.TYPE_INT_RGB);
    }

    /** @param variant {@code lossy}, {@code lossless} o {@code alpha} */
    public static byte[] webp(String variant) {
        try (InputStream input = TransferProofSamples.class.getResourceAsStream(
                "/transfer-proofs/comprobante-" + variant + ".webp")) {
            if (input == null) throw new IllegalArgumentException("No existe la muestra WebP " + variant);
            return input.readAllBytes();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public static byte[] pdf() {
        return pdf(1);
    }

    public static byte[] pdf(int pages) {
        try (var document = new PDDocument()) {
            for (int i = 0; i < pages; i++) addDrawnPage(document);
            return save(document);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** PDF que no se puede abrir sin la contraseña de usuario. */
    public static byte[] pdfWithOpenPassword() {
        return encryptedPdf("clave-de-prueba");
    }

    /** PDF cifrado solo con contraseña de propietario: se abre sin pedir contraseña. */
    public static byte[] pdfWithOwnerPasswordOnly() {
        return encryptedPdf("");
    }

    /** PDF bien formado cuyo contenido de página no es un stream Flate válido. */
    public static byte[] pdfWithCorruptContent() {
        try (var document = new PDDocument()) {
            var page = new PDPage();
            document.addPage(page);
            var stream = document.getDocument().createCOSStream();
            stream.setItem(COSName.FILTER, COSName.FLATE_DECODE);
            try (var raw = stream.createRawOutputStream()) {
                raw.write("esto no es un stream comprimido".repeat(20).getBytes(StandardCharsets.US_ASCII));
            }
            page.setContents(new PDStream(stream));
            return save(document);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** PDF de pocos KB cuyo contenido de página ocupa {@code decodedBytes} al descomprimirse. */
    public static byte[] pdfWithContentOf(int decodedBytes) {
        try (var document = new PDDocument()) {
            var page = new PDPage();
            document.addPage(page);
            byte[] spaces = new byte[decodedBytes];
            Arrays.fill(spaces, (byte) ' ');
            page.setContents(new PDStream(document, new ByteArrayInputStream(spaces), COSName.FLATE_DECODE));
            return save(document);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** PNG válido de exactamente {@code size} bytes, rellenado con un chunk auxiliar privado. */
    public static byte[] pngOfExactSize(long size) {
        byte[] base = png();
        int iend = base.length - 12;
        int padding = Math.toIntExact(size - base.length - 12);
        if (padding < 0) throw new IllegalArgumentException("Tamaño menor que el PNG base");
        var output = new ByteArrayOutputStream(Math.toIntExact(size));
        output.write(base, 0, iend);
        writeChunk(output, "prVt", new byte[padding]);
        output.write(base, iend, 12);
        return output.toByteArray();
    }

    /** PNG chico que declara una resolución enorme: no debe llegar a decodificarse. */
    public static byte[] pngDeclaring(int width, int height) {
        var output = new ByteArrayOutputStream();
        output.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        writeChunk(output, "IHDR", ByteBuffer.allocate(13).putInt(width).putInt(height)
                .put((byte) 8).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0).array());
        var deflater = new Deflater();
        deflater.setInput(new byte[1024]);
        deflater.finish();
        byte[] compressed = new byte[2048];
        int length = deflater.deflate(compressed);
        deflater.end();
        writeChunk(output, "IDAT", Arrays.copyOf(compressed, length));
        writeChunk(output, "IEND", new byte[0]);
        return output.toByteArray();
    }

    public static byte[] truncated(byte[] content, double fraction) {
        return Arrays.copyOf(content, (int) (content.length * fraction));
    }

    private static byte[] image(String format, int type) {
        var image = new BufferedImage(64, 48, type);
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++)
                image.setRGB(x, y, new Color(x * 4, y * 5, 128).getRGB());
        var output = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, format, output)) throw new IllegalStateException("Sin escritor " + format);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return output.toByteArray();
    }

    private static byte[] encryptedPdf(String userPassword) {
        try (var document = new PDDocument()) {
            addDrawnPage(document);
            document.protect(new StandardProtectionPolicy("propietario-de-prueba", userPassword,
                    new AccessPermission()));
            return save(document);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Solo figuras: con texto PDFBox buscaría fuentes del sistema al generar la muestra. */
    private static void addDrawnPage(PDDocument document) throws IOException {
        var page = new PDPage();
        document.addPage(page);
        try (var content = new PDPageContentStream(document, page)) {
            content.addRect(72, 650, 200, 30);
            content.stroke();
            for (int line = 0; line < 8; line++) {
                content.moveTo(72, 600 - line * 20);
                content.lineTo(400 - line * 25, 600 - line * 20);
            }
            content.stroke();
        }
    }

    private static byte[] save(PDDocument document) throws IOException {
        var output = new ByteArrayOutputStream();
        document.save(output);
        return output.toByteArray();
    }

    private static void writeChunk(ByteArrayOutputStream output, String type, byte[] data) {
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        var crc = new CRC32();
        crc.update(name);
        crc.update(data);
        output.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        output.writeBytes(name);
        output.writeBytes(data);
        output.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }
}
