package com.seoanalytics.seo;

import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlGuardTest {

    private static final InetAddress PUBLIC_ADDRESS;
    private static final InetAddress PRIVATE_ADDRESS;

    static {
        try {
            PUBLIC_ADDRESS = InetAddress.getByName("93.184.216.34");
            PRIVATE_ADDRESS = InetAddress.getByName("10.1.2.3");
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    private static UrlGuard guardResolvingTo(InetAddress address) {
        return new UrlGuard(host -> new InetAddress[]{address});
    }

    private final UrlGuard publicGuard = guardResolvingTo(PUBLIC_ADDRESS);

    private void assertBlocked(String url) {
        assertThatThrownBy(() -> publicGuard.validate(url))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions
                        .assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.URL_NOT_ALLOWED));
    }

    @Test
    void blocksLocalhostNames() {
        assertBlocked("http://localhost/");
        assertBlocked("http://localhost:8080/admin");
        assertBlocked("http://app.localhost/");
        assertBlocked("https://service.internal/");
        assertBlocked("https://printer.local/");
        assertBlocked("https://metadata.google.internal/computeMetadata/v1/");
    }

    @Test
    void blocksPrivateAndReservedIpLiterals() {
        assertBlocked("http://127.0.0.1/");
        assertBlocked("http://127.1.1.1/");
        assertBlocked("http://10.0.0.5/");
        assertBlocked("http://172.16.5.4/");
        assertBlocked("http://192.168.1.1/");
        assertBlocked("http://169.254.169.254/latest/meta-data/");
        assertBlocked("http://100.64.0.1/");
        assertBlocked("http://0.0.0.0/");
        assertBlocked("http://[::1]/");
        assertBlocked("http://[fc00::1]/");
        assertBlocked("http://[fe80::1]/");
    }

    @Test
    void blocksUnsupportedSchemes() {
        assertBlocked("file:///etc/passwd");
        assertBlocked("ftp://example.com/file");
        assertBlocked("gopher://example.com/");
        assertBlocked("javascript:alert(1)");
    }

    @Test
    void blocksCredentialsInUrl() {
        assertBlocked("https://user:pass@example.com/");
    }

    @Test
    void blocksNonStandardPorts() {
        assertBlocked("https://example.com:8443/");
        assertBlocked("http://example.com:9200/_cat/indices");
    }

    @Test
    void blocksHostnamesThatResolveToPrivateAddresses() {
        UrlGuard guard = guardResolvingTo(PRIVATE_ADDRESS);
        assertThatThrownBy(() -> guard.validate("https://looks-public.example/"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions
                        .assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.URL_NOT_ALLOWED));
    }

    @Test
    void allowsPublicHttpAndHttpsUrls() {
        assertThatCode(() -> publicGuard.validate("https://example.com/")).doesNotThrowAnyException();
        assertThatCode(() -> publicGuard.validate("http://example.com/path?q=1")).doesNotThrowAnyException();
        assertThatCode(() -> publicGuard.validate("https://example.com:443/")).doesNotThrowAnyException();
    }

    @Test
    void unresolvableHostIsReportedAsFetchFailure() {
        UrlGuard guard = new UrlGuard(host -> {
            throw new UnknownHostException(host);
        });
        assertThatThrownBy(() -> guard.validate("https://does-not-exist.example/"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions
                        .assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.UPSTREAM_FETCH_FAILED));
    }

    @Test
    void blankUrlIsRejected() {
        assertBlocked("   ");
    }
}
