package com.finpay.observability;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit tests (no Spring context, no Docker). */
class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void generatesAnIdWhenTheCallerSendsNone() throws Exception {
        filter.doFilter(request, response, new MockFilterChain());

        String id = response.getHeader(CorrelationId.HEADER);
        assertThat(id).isNotBlank();
        assertThat(UUID.fromString(id)).isNotNull();
    }

    @Test
    void keepsAnIdSuppliedByTheCaller() throws Exception {
        request.addHeader(CorrelationId.HEADER, "req-2026.12_abc-123");

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(CorrelationId.HEADER)).isEqualTo("req-2026.12_abc-123");
        assertThat(request.getAttribute(CorrelationId.REQUEST_ATTRIBUTE)).isEqualTo("req-2026.12_abc-123");
    }

    @Test
    void theIdIsInTheMdcWhileTheRequestIsServedAndGoneAfterwards() throws Exception {
        request.addHeader(CorrelationId.HEADER, "during-request");
        AtomicReference<String> seen = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> seen.set(CorrelationId.current()));

        assertThat(seen.get()).isEqualTo("during-request");
        assertThat(CorrelationId.current()).isNull();
    }

    @Test
    void theUserIdIsClearedToo() throws Exception {
        filter.doFilter(request, response, (req, res) -> MDC.put(CorrelationId.MDC_USER_KEY, "user-1"));

        assertThat(MDC.get(CorrelationId.MDC_USER_KEY)).isNull();
    }

    @Test
    void theMdcIsClearedEvenWhenTheRequestFails() {
        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> {
            throw new ServletException("boom");
        })).isInstanceOf(ServletException.class);

        assertThat(CorrelationId.current()).isNull();
    }

    @Test
    void unsafeValuesAreReplacedInsteadOfReachingTheLogsAndTheDatabase() throws Exception {
        String[] unsafe = {
                "abc\r\n{\"level\":\"ERROR\",\"message\":\"forged\"}",
                "has spaces",
                "a".repeat(CorrelationId.MAX_LENGTH + 1),
                "<script>",
                "   ",
        };
        for (String value : unsafe) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            MockHttpServletResponse res = new MockHttpServletResponse();
            req.addHeader(CorrelationId.HEADER, value);

            filter.doFilter(req, res, new MockFilterChain());

            String id = res.getHeader(CorrelationId.HEADER);
            assertThat(id).isNotEqualTo(value);
            assertThat(UUID.fromString(id)).isNotNull();
        }
    }

    @Test
    void anIdOfExactlyTheMaximumLengthIsAccepted() {
        String max = "a".repeat(CorrelationId.MAX_LENGTH);

        assertThat(CorrelationId.resolve(max)).isEqualTo(max);
    }
}
