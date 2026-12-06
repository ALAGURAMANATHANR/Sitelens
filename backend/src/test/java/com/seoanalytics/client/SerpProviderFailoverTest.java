package com.seoanalytics.client;

import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.util.Device;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Provider order, retries, circuit breaking and measured-only failover. */
class SerpProviderFailoverTest {

    private static final String KEYWORD = "seo tools";
    private static final String DOMAIN = "example.com";
    private static final String LOCATION = "2840";
    private static final String LANGUAGE = "en";

    @Test
    void retriesRetryablePrimaryFailureThenFailsOverToSecondary() {
        SeoDataProvider primary = provider("serpapi", "SerpApi", ProviderData.SOURCE_SERPAPI);
        SeoDataProvider secondary = provider("dataforseo", "DataForSEO", ProviderData.SOURCE_MEASURED);
        when(primary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenThrow(new ClientException(ErrorCode.PROVIDER_TIMEOUT, "primary timed out"));
        when(secondary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenReturn(new ProviderData.ProviderValue<>(new ProviderData.SerpResult(List.of(), 100), false));

        SerpProviderFailover chain = new SerpProviderFailover(List.of(primary, secondary),
                new ProviderPolicy(2, 0, 3, 60_000, 0));

        ProviderData.ProviderValue<ProviderData.SerpResult> value = fetch(chain);

        assertThat(value.providerKey()).isEqualTo("dataforseo");
        assertThat(value.providerName()).isEqualTo("DataForSEO");
        assertThat(value.fallback()).isTrue();
        assertThat(value.attempts()).extracting(ProviderData.ProviderValue.Attempt::providerKey)
                .containsExactly("serpapi", "serpapi", "dataforseo");
        assertThat(value.attempts().get(0).success()).isFalse();
        assertThat(value.attempts().get(1).errorCode()).isEqualTo("PROVIDER_TIMEOUT");
        assertThat(value.attempts().get(2).success()).isTrue();
        verify(primary, times(2)).organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt());
    }

    @Test
    void quotaFailureFailsOverWithoutRetryingTheQuotaExhaustedProvider() {
        SeoDataProvider primary = provider("serpapi", "SerpApi", ProviderData.SOURCE_SERPAPI);
        SeoDataProvider secondary = provider("dataforseo", "DataForSEO", ProviderData.SOURCE_MEASURED);
        when(primary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenThrow(new ClientException(ErrorCode.PROVIDER_QUOTA_EXCEEDED, "quota"));
        when(secondary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenReturn(new ProviderData.ProviderValue<>(new ProviderData.SerpResult(List.of(), 100), false));

        SerpProviderFailover chain = new SerpProviderFailover(List.of(primary, secondary),
                new ProviderPolicy(3, 0, 3, 60_000, 0));

        ProviderData.ProviderValue<ProviderData.SerpResult> value = fetch(chain);

        assertThat(value.providerKey()).isEqualTo("dataforseo");
        verify(primary, times(1)).organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt());
    }

    @Test
    void openCircuitSkipsProviderUntilCooldown() {
        SeoDataProvider primary = provider("serpapi", "SerpApi", ProviderData.SOURCE_SERPAPI);
        SeoDataProvider secondary = provider("dataforseo", "DataForSEO", ProviderData.SOURCE_MEASURED);
        when(primary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenThrow(new ClientException(ErrorCode.PROVIDER_ERROR, "broken"));
        when(secondary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenReturn(new ProviderData.ProviderValue<>(new ProviderData.SerpResult(List.of(), 100), false));

        SerpProviderFailover chain = new SerpProviderFailover(List.of(primary, secondary),
                new ProviderPolicy(1, 0, 1, 60_000, 0));

        fetch(chain);
        ProviderData.ProviderValue<ProviderData.SerpResult> second = fetch(chain);

        assertThat(second.providerKey()).isEqualTo("dataforseo");
        assertThat(second.attempts()).extracting(ProviderData.ProviderValue.Attempt::errorCode)
                .contains("CIRCUIT_OPEN");
        verify(primary, times(1)).organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt());
    }

    @Test
    void surfacesAggregateFailureAfterAllMeasuredProvidersFail() {
        SeoDataProvider primary = provider("serpapi", "SerpApi", ProviderData.SOURCE_SERPAPI);
        SeoDataProvider secondary = provider("dataforseo", "DataForSEO", ProviderData.SOURCE_MEASURED);
        when(primary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenThrow(new ClientException(ErrorCode.PROVIDER_ERROR, "primary"));
        when(secondary.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenThrow(new ClientException(ErrorCode.PROVIDER_ERROR, "secondary"));

        SerpProviderFailover chain = new SerpProviderFailover(List.of(primary, secondary),
                new ProviderPolicy(1, 0, 3, 60_000, 0));

        assertThatThrownBy(() -> fetch(chain))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.code()).isEqualTo(ErrorCode.PROVIDER_ERROR);
                    assertThat(api.details()).containsKey("attempts");
                    assertThat(api.details()).doesNotContainKey("fallbackAttempted");
                });
    }

    @Test
    void preservesDocumentedNotConfiguredErrorFromFirstMeasuredProvider() {
        SeoDataProvider serpApi = unconfiguredProvider("serpapi");
        when(serpApi.organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt()))
                .thenThrow(ApiException.providerNotConfigured("SerpApi is not configured.",
                        java.util.Map.of("provider", "serpapi", "missingProperties", List.of("SERP_API_KEY"))));

        SerpProviderFailover chain = new SerpProviderFailover(List.of(serpApi,
                unconfiguredProvider("dataforseo")), new ProviderPolicy(1, 0, 3, 60_000, 0));

        assertThatThrownBy(() -> fetch(chain))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.code()).isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED);
                    assertThat(api.getMessage()).isEqualTo("SerpApi is not configured.");
                });
    }

    private static ProviderData.ProviderValue<ProviderData.SerpResult> fetch(SerpProviderFailover chain) {
        return chain.fetch(KEYWORD, DOMAIN, LOCATION, LANGUAGE, Device.DESKTOP, 100);
    }

    private static SeoDataProvider provider(String key, String name, String source) {
        SeoDataProvider provider = mock(SeoDataProvider.class);
        when(provider.providerKey()).thenReturn(key);
        when(provider.providerName()).thenReturn(name);
        when(provider.source()).thenReturn(source);
        when(provider.isConfigured()).thenReturn(true);
        return provider;
    }

    private static SeoDataProvider unconfiguredProvider(String key) {
        SeoDataProvider provider = mock(SeoDataProvider.class);
        when(provider.providerKey()).thenReturn(key);
        when(provider.providerName()).thenReturn(key);
        when(provider.isConfigured()).thenReturn(false);
        return provider;
    }
}
