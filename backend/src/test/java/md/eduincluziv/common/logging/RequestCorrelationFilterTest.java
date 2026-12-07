package md.eduincluziv.common.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import jakarta.servlet.FilterChain;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestCorrelationFilterTest {
    private final RequestCorrelationFilter filter = new RequestCorrelationFilter();

    @Test
    void assignsServerGeneratedIdAndClearsMdcAfterRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestCorrelationFilter.HEADER, "untrusted-client-value\r\nforged=true");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] observed = new String[1];
        FilterChain chain = (incoming, outgoing) -> observed[0] = MDC.get(RequestCorrelationFilter.MDC_KEY);

        filter.doFilter(request, response, chain);

        String responseId = response.getHeader(RequestCorrelationFilter.HEADER);
        assertNotEquals("untrusted-client-value\r\nforged=true", responseId);
        assertEquals(UUID.fromString(responseId).toString(), responseId);
        assertEquals(responseId, request.getAttribute(RequestCorrelationFilter.ATTRIBUTE));
        assertEquals(responseId, observed[0]);
        assertNull(MDC.get(RequestCorrelationFilter.MDC_KEY));
    }
}
