package com.gestionesteticaintegral.payments.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.gestionesteticaintegral.payments.service.TransferProofValidator.Format;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.support.fixtures.TransferProofSamples;

class TransferProofValidatorTest {
    private final TransferProofValidator validator = new TransferProofValidator();

    static Stream<Arguments> validSamples() {
        return Stream.of(
                Arguments.of("PDF", TransferProofSamples.pdf(), Format.PDF),
                Arguments.of("PDF de varias páginas", TransferProofSamples.pdf(3), Format.PDF),
                Arguments.of("PDF con contraseña solo de propietario",
                        TransferProofSamples.pdfWithOwnerPasswordOnly(), Format.PDF),
                Arguments.of("JPEG", TransferProofSamples.jpeg(), Format.JPEG),
                Arguments.of("PNG", TransferProofSamples.png(), Format.PNG),
                Arguments.of("WebP con pérdida", TransferProofSamples.webp("lossy"), Format.WEBP),
                Arguments.of("WebP sin pérdida", TransferProofSamples.webp("lossless"), Format.WEBP),
                Arguments.of("WebP con transparencia", TransferProofSamples.webp("alpha"), Format.WEBP));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validSamples")
    void acceptsRealFilesOfEverySupportedFormat(String name, byte[] content, Format expected) {
        byte[] original = content.clone();

        assertThat(validator.validate(content)).isEqualTo(expected);
        assertThat(content).as("la validación no modifica los bytes").isEqualTo(original);
    }

    @Test
    void acceptsAValidFileOfExactlyTheSizeLimit() {
        byte[] content = TransferProofSamples.pngOfExactSize(TransferProofValidator.MAX_BYTES);

        assertThat(content).hasSize((int) TransferProofValidator.MAX_BYTES);
        assertThat(validator.validate(content)).isEqualTo(Format.PNG);
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertRejected(null, "INVALID_PROOF");
        assertRejected(new byte[0], "INVALID_PROOF");
        byte[] oversized = Arrays.copyOf(TransferProofSamples.pdf(), (int) TransferProofValidator.MAX_BYTES + 1);
        assertRejected(oversized, "FILE_TOO_LARGE");
    }

    static Stream<Arguments> headerOnlyFiles() {
        return Stream.of(
                Arguments.of("%PDF", ascii("%PDF"), "INVALID_PROOF"),
                Arguments.of("cabecera PDF y %%EOF", ascii("%PDF-1.7\n%%EOF\n"), "PROOF_UNREADABLE"),
                Arguments.of("firma PNG", new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, "PROOF_UNREADABLE"),
                Arguments.of("marcador JPEG", new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0},
                        "PROOF_UNREADABLE"),
                Arguments.of("cabecera RIFF WebP", Arrays.copyOf(TransferProofSamples.webp("lossy"), 20),
                        "PROOF_UNREADABLE"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("headerOnlyFiles")
    void rejectsFilesThatOnlyContainAHeader(String name, byte[] content, String code) {
        assertRejected(content, code);
    }

    static Stream<Arguments> truncatedFiles() {
        return Stream.of(
                Arguments.of("PDF", TransferProofSamples.truncated(TransferProofSamples.pdf(), 0.6)),
                Arguments.of("PDF sin el último byte", TransferProofSamples.truncated(TransferProofSamples.pdf(),
                        0.995)),
                Arguments.of("JPEG", TransferProofSamples.truncated(TransferProofSamples.jpeg(), 0.6)),
                Arguments.of("PNG", TransferProofSamples.truncated(TransferProofSamples.png(), 0.6)),
                Arguments.of("WebP con pérdida", TransferProofSamples.truncated(TransferProofSamples.webp("lossy"), 0.7)),
                Arguments.of("WebP sin pérdida",
                        TransferProofSamples.truncated(TransferProofSamples.webp("lossless"), 0.7)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("truncatedFiles")
    void rejectsTruncatedFiles(String name, byte[] content) {
        assertRejected(content, "PROOF_UNREADABLE");
    }

    @Test
    void rejectsCorruptContentEvenWhenTheFileLooksComplete() {
        assertRejected(TransferProofSamples.pdfWithCorruptContent(), "PROOF_UNREADABLE");

        byte[] png = TransferProofSamples.png();
        int idat = indexOf(png, ascii("IDAT"));
        for (int i = idat + 6; i < idat + 26; i++) png[i] = (byte) 0xa5;
        assertRejected(png, "PROOF_UNREADABLE");
    }

    @Test
    void rejectsContentOutsideTheSupportedFormats() {
        assertRejected(ascii("Transferencia realizada el lunes"), "INVALID_PROOF");
        assertRejected(ascii("<html><body>comprobante</body></html>"), "INVALID_PROOF");
        assertRejected(ascii("GIF89a\u0001\u0000\u0001\u0000"), "INVALID_PROOF");
        assertRejected(new byte[] {'P', 'K', 3, 4, 20, 0, 0, 0}, "INVALID_PROOF");
    }

    @Test
    void asksForACopyWithoutPasswordWhenThePdfCannotBeOpened() {
        assertThatThrownBy(() -> validator.validate(TransferProofSamples.pdfWithOpenPassword()))
                .isInstanceOfSatisfying(BusinessRuleException.class, error -> {
                    assertThat(error.getCode()).isEqualTo("PROOF_PASSWORD_PROTECTED");
                    assertThat(error.getMessage()).contains("sin contraseña");
                });
    }

    @Test
    void rejectsImagesWhoseResolutionWouldUseDisproportionateMemory() {
        byte[] wide = TransferProofSamples.pngDeclaring(TransferProofValidator.MAX_IMAGE_SIDE + 1, 10);
        byte[] huge = TransferProofSamples.pngDeclaring(9_000, 9_000);

        assertThat(huge.length).as("unos pocos bytes que declaran 81 megapíxeles").isLessThan(200);
        assertRejected(wide, "PROOF_RESOLUTION_TOO_HIGH");
        assertRejected(huge, "PROOF_RESOLUTION_TOO_HIGH");
    }

    @Test
    void limitsPdfPagesAndDecompressedContent() {
        assertThat(validator.validate(TransferProofSamples.pdf(TransferProofValidator.MAX_PDF_PAGES)))
                .isEqualTo(Format.PDF);
        assertRejected(TransferProofSamples.pdf(TransferProofValidator.MAX_PDF_PAGES + 1), "PROOF_TOO_COMPLEX");

        byte[] bomb = TransferProofSamples.pdfWithContentOf(
                (int) TransferProofValidator.MAX_PDF_CONTENT_BYTES + 1024);
        assertThat(bomb.length).as("PDF chico que se expande al descomprimirse").isLessThan(256 * 1024);
        assertRejected(bomb, "PROOF_TOO_COMPLEX");
    }

    @Test
    void errorMessagesAreSpanishAndDoNotExposeInternals() {
        assertThatThrownBy(() -> validator.validate(TransferProofSamples.truncated(TransferProofSamples.pdf(), 0.5)))
                .isInstanceOfSatisfying(BusinessRuleException.class, error -> assertThat(error.getMessage())
                        .startsWith("No pudimos leer el comprobante")
                        .doesNotContain("pdfbox", "Exception", "/", "\\"));
    }

    private void assertRejected(byte[] content, String code) {
        assertThatThrownBy(() -> validator.validate(content))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static int indexOf(byte[] bytes, byte[] target) {
        for (int i = 0; i <= bytes.length - target.length; i++)
            if (Arrays.equals(bytes, i, i + target.length, target, 0, target.length)) return i;
        throw new IllegalArgumentException("No se encontró la secuencia");
    }
}
