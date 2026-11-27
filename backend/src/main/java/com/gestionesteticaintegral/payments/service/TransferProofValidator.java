package com.gestionesteticaintegral.payments.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.springframework.stereotype.Component;

import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.twelvemonkeys.imageio.plugins.jpeg.JPEGImageReaderSpi;
import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;

/**
 * Comprueba que un comprobante sea de verdad un PDF, JPEG, PNG o WebP legible antes de guardarlo.
 * El formato se deduce del contenido, nunca del nombre ni del Content-Type que manda el navegador,
 * y el archivo se interpreta con un lector de ese formato para descartar archivos dañados o incompletos.
 * Solo revisa la estructura: no lee lo que dice el comprobante ni confirma la transferencia.
 *
 * <p>Los límites evitan que un archivo chico consuma memoria desproporcionada al decodificarse:
 * las imágenes se miden antes de decodificarse y se decodifican submuestreadas, y el contenido de
 * las páginas de un PDF se descomprime con un tope. Nada del documento se ejecuta ni se dibuja.
 */
@Component
public class TransferProofValidator {
    /** 10 MiB, igual que {@code spring.servlet.multipart.max-file-size} y el aviso del frontend. */
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    static final int MAX_PDF_PAGES = 20;
    /** Suma del contenido descomprimido de todas las páginas de un PDF. */
    static final long MAX_PDF_CONTENT_BYTES = 32L * 1024 * 1024;
    static final int MAX_IMAGE_SIDE = 12_000;
    static final long MAX_IMAGE_PIXELS = 50_000_000L;
    /** El lector WebP decodifica la imagen completa en memoria: se le permite menos resolución. */
    static final long MAX_WEBP_PIXELS = 25_000_000L;
    /** Píxeles de la copia submuestreada con la que se verifica que la imagen se decodifica entera. */
    private static final long CHECK_PIXELS = 4_000_000L;
    private static final byte[] PDF_HEADER = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PDF_EOF = "%%EOF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
    private static final byte[] PNG_END = {0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xae, 0x42, 0x60, (byte) 0x82};

    public enum Format {
        PDF(".pdf"), JPEG(".jpg"), PNG(".png"), WEBP(".webp");

        private final String extension;

        Format(String extension) {
            this.extension = extension;
        }

        public String extension() {
            return extension;
        }
    }

    /**
     * @return el formato real del comprobante
     * @throws BusinessRuleException si el archivo está vacío, excede los límites, no es un formato
     *         admitido o no puede interpretarse completo
     */
    public Format validate(byte[] content) {
        if (content == null || content.length == 0)
            throw new BusinessRuleException("INVALID_PROOF", "Elegí un archivo PDF o imagen de hasta 10 MB");
        if (content.length > MAX_BYTES) throw tooLarge();
        Format format = detect(content);
        if (format == null)
            throw new BusinessRuleException("INVALID_PROOF", "El archivo debe ser PDF, JPG, PNG o WebP");
        if (format == Format.PDF) checkPdf(content);
        else checkImage(content, format);
        return format;
    }

    static BusinessRuleException tooLarge() {
        return new BusinessRuleException("FILE_TOO_LARGE",
                "El archivo pesa más de 10 MB. Probá con una foto más liviana o un PDF más chico.");
    }

    private static Format detect(byte[] bytes) {
        if (startsWith(bytes, PDF_HEADER)) return Format.PDF;
        if (startsWith(bytes, PNG_SIGNATURE)) return Format.PNG;
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff)
            return Format.JPEG;
        if (bytes.length >= 12 && startsWith(bytes, "RIFF".getBytes(StandardCharsets.US_ASCII))
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') return Format.WEBP;
        return null;
    }

    private static void checkPdf(byte[] content) {
        // Un PDF termina con %%EOF dentro del último KiB: si falta, el archivo quedó cortado.
        if (indexOf(content, PDF_EOF, Math.max(0, content.length - 1024)) < 0) throw unreadable();
        // La memoria auxiliar de PDFBox queda acotada y en RAM: no escribe archivos temporales.
        var cache = MemoryUsageSetting.setupMainMemoryOnly(MAX_PDF_CONTENT_BYTES).streamCache;
        try (PDDocument document = Loader.loadPDF(content, "", null, null, cache)) {
            int pages = 0;
            long contentBytes = 0;
            for (PDPage page : document.getPages()) {
                if (++pages > MAX_PDF_PAGES) throw tooComplex();
                // Con cifrado sin contraseña de apertura los streams llegan cifrados: basta la estructura.
                if (document.isEncrypted()) continue;
                var streams = page.getContentStreams();
                while (streams.hasNext())
                    contentBytes += decodedLength(streams.next().getCOSObject(), MAX_PDF_CONTENT_BYTES - contentBytes);
            }
            if (pages == 0) throw unreadable();
        } catch (InvalidPasswordException exception) {
            throw new BusinessRuleException("PROOF_PASSWORD_PROTECTED",
                    "El PDF está protegido con contraseña. Subí una copia sin contraseña.");
        } catch (BusinessRuleException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw unreadable();
        }
    }

    /**
     * Descomprime el contenido de una página con un tope propio, porque PDFBox lo descomprime
     * entero en memoria. Los filtros distintos de Flate (poco comunes en el contenido de páginas)
     * solo se leen crudos.
     */
    private static long decodedLength(COSStream stream, long budget) throws IOException {
        COSBase filters = stream.getFilters();
        if (filters instanceof COSArray array && array.size() == 1) filters = array.getObject(0);
        try (InputStream raw = stream.createRawInputStream()) {
            byte[] encoded = raw.readAllBytes();
            if (filters == null || filters instanceof COSArray array && array.size() == 0)
                return within(encoded.length, budget);
            if (!COSName.FLATE_DECODE.equals(filters) && !COSName.FLATE_DECODE_ABBREVIATION.equals(filters))
                return 0;
            return inflatedLength(encoded, budget);
        }
    }

    private static long inflatedLength(byte[] encoded, long budget) {
        var inflater = new Inflater();
        try {
            inflater.setInput(encoded);
            byte[] buffer = new byte[16 * 1024];
            long total = 0;
            while (!inflater.finished()) {
                int read = inflater.inflate(buffer);
                // Sin más datos que leer: los lectores de PDF toleran streams Flate sin cierre.
                if (read == 0 && (inflater.needsInput() || inflater.needsDictionary())) break;
                total = within(total + read, budget);
            }
            return total;
        } catch (DataFormatException exception) {
            throw unreadable();
        } finally {
            inflater.end();
        }
    }

    private static long within(long size, long budget) {
        if (size > budget) throw tooComplex();
        return size;
    }

    private static void checkImage(byte[] content, Format format) {
        // PNG cierra con IEND y RIFF declara su tamaño: si no coinciden, el archivo quedó cortado.
        if (format == Format.PNG && !endsWith(content, PNG_END)) throw unreadable();
        if (format == Format.WEBP && !riffSizeMatches(content)) throw unreadable();
        ImageReader reader = reader(format);
        List<String> warnings = new ArrayList<>();
        reader.addIIOReadWarningListener((source, warning) -> warnings.add(warning));
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
            reader.setInput(input, true, true);
            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            long pixels = (long) width * height;
            if (width <= 0 || height <= 0) throw unreadable();
            if (width > MAX_IMAGE_SIDE || height > MAX_IMAGE_SIDE
                    || pixels > (format == Format.WEBP ? MAX_WEBP_PIXELS : MAX_IMAGE_PIXELS))
                throw new BusinessRuleException("PROOF_RESOLUTION_TOO_HIGH",
                        "La imagen tiene demasiada resolución. Subí una captura de pantalla o una foto más chica.");
            // Se decodifica la imagen completa, pero guardando solo una copia reducida.
            var param = reader.getDefaultReadParam();
            int step = (int) Math.ceil(Math.sqrt((double) pixels / CHECK_PIXELS));
            if (step > 1) param.setSourceSubsampling(step, step, 0, 0);
            // Los lectores avisan con advertencias (no excepciones) de datos faltantes o corruptos.
            if (reader.read(0, param) == null || !warnings.isEmpty()) throw unreadable();
        } catch (BusinessRuleException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw unreadable();
        } finally {
            reader.dispose();
        }
    }

    /** Lectores elegidos explícitamente: no dependen de cómo ImageIO descubra los plugins en el jar. */
    private static ImageReader reader(Format format) {
        try {
            return switch (format) {
                case JPEG -> registered(JPEGImageReaderSpi.class, JPEGImageReaderSpi::new).createReaderInstance(null);
                case WEBP -> registered(WebPImageReaderSpi.class, WebPImageReaderSpi::new).createReaderInstance(null);
                case PNG -> ImageIO.getImageReadersByFormatName("png").next();
                case PDF -> throw new IllegalArgumentException("PDF no es una imagen");
            };
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo preparar el lector de imágenes", exception);
        }
    }

    /** El lector JPEG de TwelveMonkeys se apoya en el de Java, que recién obtiene al registrarse. */
    private static synchronized <T extends ImageReaderSpi> T registered(Class<T> type, Supplier<T> create) {
        var registry = IIORegistry.getDefaultInstance();
        T provider = registry.getServiceProviderByClass(type);
        if (provider == null) {
            provider = create.get();
            registry.registerServiceProvider(provider, ImageReaderSpi.class);
        }
        return provider;
    }

    private static boolean riffSizeMatches(byte[] bytes) {
        long size = (bytes[4] & 0xffL) | (bytes[5] & 0xffL) << 8 | (bytes[6] & 0xffL) << 16 | (bytes[7] & 0xffL) << 24;
        // El último chunk se rellena hasta un tamaño par.
        return bytes.length == size + 8 || size % 2 == 1 && bytes.length == size + 9;
    }

    private static BusinessRuleException unreadable() {
        return new BusinessRuleException("PROOF_UNREADABLE",
                "No pudimos leer el comprobante: el archivo está dañado o incompleto. "
                        + "Volvé a descargarlo o sacá una nueva captura y subilo de nuevo.");
    }

    private static BusinessRuleException tooComplex() {
        return new BusinessRuleException("PROOF_TOO_COMPLEX",
                "El PDF es demasiado extenso para revisarlo. Subí solo la página del comprobante.");
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static boolean endsWith(byte[] bytes, byte[] suffix) {
        return bytes.length >= suffix.length
                && Arrays.equals(bytes, bytes.length - suffix.length, bytes.length, suffix, 0, suffix.length);
    }

    private static int indexOf(byte[] bytes, byte[] target, int from) {
        for (int i = from; i <= bytes.length - target.length; i++)
            if (Arrays.equals(bytes, i, i + target.length, target, 0, target.length)) return i;
        return -1;
    }
}
