package kz.nomadpack.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

    @Test
    void preservesValidCorrelationIdInMdcAndResponseHeader() throws Exception {
        var filter = new CorrelationIdFilter();
        var request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER_NAME, "corr-123.abc");
        var response = new MockHttpServletResponse();

        FilterChain chain = (req, res) -> assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo("corr-123.abc");
        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(CorrelationIdFilter.HEADER_NAME)).isEqualTo("corr-123.abc");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void generatesUuidWhenCorrelationHeaderMissingOrInvalid() throws Exception {
        var filter = new CorrelationIdFilter();
        var request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER_NAME, "invalid header with spaces!");
        var response = new MockHttpServletResponse();

        FilterChain chain = (req, res) -> assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNotBlank();
        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(CorrelationIdFilter.HEADER_NAME))
                .isNotBlank()
                .isNotEqualTo("invalid header with spaces!");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }
}
