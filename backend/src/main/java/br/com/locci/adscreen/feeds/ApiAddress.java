package br.com.locci.adscreen.feeds;

import java.net.InetAddress;
import java.net.Inet6Address;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

/** O endereço de uma API que o cliente escreve. Quem abre é o servidor, então só vale o que está na internet. */
public final class ApiAddress {

    private static final int MAX = 300;
    private static final Set<Integer> PORTS = Set.of(-1, 80, 443, 8080, 8443);

    private ApiAddress() {
    }

    /** "api.sualoja.com.br/fila" vira "https://api.sualoja.com.br/fila". */
    public static String checked(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Escreva o endereço da API.");
        }
        String address = text.strip();
        if (!address.contains("://")) {
            address = "https://" + address;
        }
        if (address.length() > MAX) {
            throw new IllegalArgumentException("O endereço pode ter no máximo " + MAX + " caracteres.");
        }
        try {
            URI uri = new URI(address);
            if (uri.getHost() != null && uri.getUserInfo() == null && uri.getScheme().toLowerCase().matches("https?")) {
                return address;
            }
        } catch (java.net.URISyntaxException e) {
            // cai no erro abaixo
        }
        throw new IllegalArgumentException("Esse endereço não parece uma API. Escreva como https://api.sualoja.com.br/fila.");
    }

    static boolean isPortAllowed(URI uri) {
        return PORTS.contains(uri.getPort());
    }

    /** Nem a rede do servidor, nem os outros programas dele, nem o serviço de metadados das nuvens. */
    static boolean isPublic(InetAddress ip) {
        if (ip.isAnyLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress() || ip.isSiteLocalAddress() || ip.isMulticastAddress()) {
            return false;
        }
        byte[] b = ip.getAddress();
        int first = b[0] & 0xff;
        int second = b[1] & 0xff;
        if (ip instanceof Inet6Address) {
            return (first & 0xe0) == 0x20 // só a faixa pública, e nela sem os túneis que levam a um IPv4
                    && !(first == 0x20 && second == 0x02) && !(first == 0x20 && second == 0x01 && b[2] == 0 && b[3] == 0);
        }
        return first != 0 && first < 240
                && !(first == 100 && second >= 64 && second < 128)
                && !(first == 192 && second == 0 && b[2] == 0)
                && !(first == 198 && (second == 18 || second == 19));
    }

    /** Como a TV conhece a API, sem ver o endereço. */
    public static String alias(String address) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(address.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
