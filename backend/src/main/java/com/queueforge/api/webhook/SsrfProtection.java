package com.queueforge.api.webhook;

import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Arrays;

@Component
public class SsrfProtection {
    public void validate(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl.trim());
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getUserInfo() != null || uri.getHost() == null || uri.getPort() == 0) {
                throw new IllegalArgumentException("Webhook URL must use HTTP(S), contain a hostname, and no credentials");
            }
            if (uri.getPort() < -1 || uri.getPort() > 65535) throw new IllegalArgumentException("Webhook URL has an invalid port");
            Arrays.stream(InetAddress.getAllByName(uri.getHost())).forEach(this::validateAddress);
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("Webhook URL could not be resolved safely");
        }
    }

    private void validateAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()
                || isPrivateIpv4(address) || isPrivateIpv6(address) || isReservedIpv4(address)) {
            throw new IllegalArgumentException("Webhook URL resolves to a private or local network address");
        }
    }

    private boolean isPrivateIpv4(InetAddress address) {
        if (!(address instanceof Inet4Address)) return false;
        byte[] b = address.getAddress();
        int first = b[0] & 255, second = b[1] & 255;
        return first == 10 || (first == 172 && second >= 16 && second <= 31) || (first == 192 && second == 168)
                || first == 169 && second == 254 || first == 100 && second >= 64 && second <= 127;
    }

    private boolean isPrivateIpv6(InetAddress address) {
        if (!(address instanceof Inet6Address)) return false;
        byte[] b = address.getAddress();
        if ((b[0] & 0xfe) == 0xfc || (b[0] & 0xff) == 0xfe && (b[1] & 0xc0) == 0x80) return true;
        if (isIpv4Mapped(b)) {
            byte[] mapped = java.util.Arrays.copyOfRange(b, 12, 16);
            try {
                InetAddress mappedAddress = InetAddress.getByAddress(mapped);
                return isPrivateIpv4(mappedAddress) || isReservedIpv4(mappedAddress);
            } catch (java.net.UnknownHostException exception) {
                return true;
            }
        }
        return false;
    }

    private boolean isIpv4Mapped(byte[] address) {
        for (int index = 0; index < 10; index++) if (address[index] != 0) return false;
        return address[10] == (byte) 0xff && address[11] == (byte) 0xff;
    }

    private boolean isReservedIpv4(InetAddress address) {
        return address instanceof Inet4Address && isReservedIpv4(address.getAddress());
    }

    private boolean isReservedIpv4(byte[] bytes) {
        int first = bytes[0] & 255, second = bytes[1] & 255;
        return first == 0 || first >= 240
                || (first == 100 && second >= 64 && second <= 127)
                || (first == 192 && second == 0)
                || (first == 192 && second == 31 && (bytes[2] & 255) == 0)
                || (first == 198 && second >= 18 && second <= 19)
                || (first == 198 && second == 51 && (bytes[2] & 255) == 100)
                || (first == 203 && second == 0 && (bytes[2] & 255) == 113);
    }
}
