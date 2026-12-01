package com.pte.aiconfig.internal.guard;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.snapshot.EnvAiDefaults;
import com.pte.aiconfig.internal.snapshot.ProviderSpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Collection;
import java.util.Objects;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The server calls whatever address the admin types, so the address is checked before it is saved and again before
 * each test call: {@code https} only, and no host that resolves to a loopback, private, link-local, multicast or
 * unique-local address. A host the deployment's environment already points at (Kokoro on the Docker network) is
 * trusted: it may use {@code http} and a private address, so nobody has to keep a separate host list.
 */
@Component
public class ProviderAddressGuard {

    /** Resolves a host to its addresses; replaced in tests so no real DNS lookup happens. */
    @FunctionalInterface
    public interface HostResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private static final String HTTPS = "https";
    private static final String HTTP = "http";
    private static final int UNIQUE_LOCAL_PREFIX = 0xfc;
    private static final int UNIQUE_LOCAL_MASK = 0xfe;

    private final Set<String> trustedHosts;
    private final HostResolver resolver;

    @Autowired
    public ProviderAddressGuard(EnvAiDefaults envDefaults) {
        this(envDefaults.providers().values().stream().map(ProviderSpec::baseUrl).filter(Objects::nonNull)
                .map(ProviderAddressGuard::hostOf).filter(Objects::nonNull).toList(), InetAddress::getAllByName);
    }

    public ProviderAddressGuard(Collection<String> trustedHosts, HostResolver resolver) {
        this.trustedHosts = trustedHosts.stream().map(String::strip).filter(host -> !host.isEmpty())
                .map(host -> host.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
        this.resolver = resolver;
    }

    /** @throws AiConfigException {@code AI_PROVIDER_ADDRESS_REFUSED} with no detail about what the host resolved to */
    public void check(String baseUrl) {
        URI uri;
        try {
            uri = URI.create(baseUrl.strip());
        } catch (IllegalArgumentException ex) {
            throw refused();
        }
        String host = uri.getHost();
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (host == null || uri.getUserInfo() != null) {
            throw refused();
        }
        boolean trusted = trustedHosts.contains(host.toLowerCase(Locale.ROOT));
        if (!HTTPS.equals(scheme) && !(trusted && HTTP.equals(scheme))) {
            throw refused();
        }
        if (trusted) {
            return;
        }
        try {
            for (InetAddress address : resolver.resolve(host)) {
                if (isInternal(address)) {
                    throw refused();
                }
            }
        } catch (UnknownHostException ex) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_UNREACHABLE);
        }
    }

    private static String hostOf(String url) {
        try {
            return URI.create(url.strip()).getHost();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static boolean isInternal(InetAddress address) {
        if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || address.isAnyLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        return address instanceof Inet6Address
                && (address.getAddress()[0] & UNIQUE_LOCAL_MASK) == UNIQUE_LOCAL_PREFIX;
    }

    private static AiConfigException refused() {
        return new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_ADDRESS_REFUSED);
    }
}
