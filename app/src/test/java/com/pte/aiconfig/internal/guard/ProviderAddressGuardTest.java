package com.pte.aiconfig.internal.guard;

import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.snapshot.EnvAiDefaults;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProviderAddressGuardTest {

    /** Every host resolves to the given literal, so no real DNS lookup happens. */
    private static ProviderAddressGuard resolvingTo(String ip, String... trustedHosts) {
        return new ProviderAddressGuard(List.of(trustedHosts), host -> new InetAddress[]{InetAddress.getByName(ip)});
    }

    @Test
    void aPublicHttpsAddressPasses() {
        assertThatCode(() -> resolvingTo("93.184.216.34").check("https://gateway.example/v1")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.0.0.5", "172.16.3.4", "192.168.1.9", "169.254.169.254", "0.0.0.0",
            "::1", "fd00::1", "fe80::1", "224.0.0.1"})
    void aHostResolvingToAnInternalAddressIsRefused(String ip) {
        assertThatThrownBy(() -> resolvingTo(ip).check("https://looks-public.example/v1"))
                .isInstanceOf(AiConfigException.class).hasMessage("AI_PROVIDER_ADDRESS_REFUSED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://gateway.example/v1", "ftp://gateway.example", "https://user:pw@gateway.example",
            "not a url", "//gateway.example"})
    void anythingButPlainHttpsIsRefused(String url) {
        assertThatThrownBy(() -> resolvingTo("93.184.216.34").check(url))
                .isInstanceOf(AiConfigException.class).hasMessage("AI_PROVIDER_ADDRESS_REFUSED");
    }

    @Test
    void aTrustedInternalHostMayUseHttpAndAPrivateAddress() {
        assertThatCode(() -> resolvingTo("172.18.0.7", "kokoro").check("http://kokoro:8880"))
                .doesNotThrowAnyException();
    }

    @Test
    void theHostsNamedInTheEnvironmentAreTrustedAndNoOtherInternalHost() {
        MockEnvironment env = new MockEnvironment().withProperty("itembank.generation.kokoro.base-url", "http://kokoro:8880");
        ProviderAddressGuard guard = new ProviderAddressGuard(new EnvAiDefaults(env));

        assertThatCode(() -> guard.check("http://kokoro:8880/v1")).doesNotThrowAnyException();
        assertThatThrownBy(() -> guard.check("http://postgres:5432"))
                .isInstanceOf(AiConfigException.class).hasMessage("AI_PROVIDER_ADDRESS_REFUSED");
    }

    @Test
    void anUnknownHostIsReportedAsUnreachable() {
        ProviderAddressGuard guard = new ProviderAddressGuard(List.of(), host -> {
            throw new UnknownHostException(host);
        });

        assertThatThrownBy(() -> guard.check("https://nowhere.example"))
                .isInstanceOf(AiConfigException.class).hasMessage("AI_PROVIDER_UNREACHABLE");
    }
}
