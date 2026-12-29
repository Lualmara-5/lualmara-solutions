package com.lualmara.solutions.model;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

public enum TipoAdjunto {
    PDF("application/pdf"),
    JPEG("image/jpeg"),
    PNG("image/png");

    private static final Pattern ENCABEZADO_PDF = Pattern.compile("%PDF-[12]\\.[0-9][\\r\\n]");
    private static final Pattern FINAL_PDF = Pattern.compile("startxref\\s+(\\d{1,10})\\s+%%EOF[\\x00\\s]*\\z");
    private static final Pattern REFERENCIA_PDF = Pattern.compile("(?:xref\\s|\\d+\\s+\\d+\\s+obj\\b)");
    private static final byte[] FINAL_PNG = {0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xae, 0x42, 0x60, (byte) 0x82};
    private static final byte[] FINAL_JPEG = {(byte) 0xff, (byte) 0xd9};

    private final String tipoContenido;

    TipoAdjunto(String tipoContenido) {
        this.tipoContenido = tipoContenido;
    }

    public String tipoContenido() {
        return tipoContenido;
    }

    public static TipoAdjunto porNombre(String nombre) {
        int punto = nombre.lastIndexOf('.');
        if (punto <= 0) {
            return null;
        }
        return switch (nombre.substring(punto + 1).toLowerCase(Locale.ROOT)) {
            case "pdf" -> PDF;
            case "jpg", "jpeg" -> JPEG;
            case "png" -> PNG;
            default -> null;
        };
    }

    public boolean coincideCon(byte[] contenido) {
        return switch (this) {
            case PDF -> esPdf(contenido);
            case JPEG -> terminaCon(contenido, FINAL_JPEG) && esImagen(contenido, "JPEG");
            case PNG -> terminaCon(contenido, FINAL_PNG) && esImagen(contenido, "PNG");
        };
    }

    private static boolean esPdf(byte[] contenido) {
        if (!ENCABEZADO_PDF.matcher(texto(contenido, 0, 9)).matches()) {
            return false;
        }
        var finalPdf = FINAL_PDF.matcher(texto(contenido, Math.max(0, contenido.length - 1024), 1024));
        if (!finalPdf.find()) {
            return false;
        }
        long referencia = Long.parseLong(finalPdf.group(1));
        return referencia > 0 && referencia < contenido.length
                && REFERENCIA_PDF.matcher(texto(contenido, (int) referencia, 64)).lookingAt();
    }

    private static boolean esImagen(byte[] contenido, String formato) {
        try (var entrada = new MemoryCacheImageInputStream(new ByteArrayInputStream(contenido))) {
            var lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) {
                return false;
            }
            var lector = lectores.next();
            try {
                lector.setInput(entrada, true, true);
                return formato.equalsIgnoreCase(lector.getFormatName())
                        && lector.getWidth(0) > 0 && lector.getHeight(0) > 0;
            } finally {
                lector.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            return false;
        }
    }

    private static boolean terminaCon(byte[] contenido, byte[] marcador) {
        return contenido.length >= marcador.length && Arrays.equals(
                contenido, contenido.length - marcador.length, contenido.length, marcador, 0, marcador.length);
    }

    private static String texto(byte[] contenido, int inicio, int longitudMaxima) {
        return new String(contenido, inicio, Math.min(longitudMaxima, contenido.length - inicio),
                StandardCharsets.ISO_8859_1);
    }
}
