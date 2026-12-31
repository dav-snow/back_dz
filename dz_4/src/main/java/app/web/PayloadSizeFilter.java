package app.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;

@Component
public class PayloadSizeFilter extends OncePerRequestFilter {

    private static final int MAX_BODY_SIZE = 1_000_000;

    static class PayloadTooLargeException extends RuntimeException {
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BODY_SIZE) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            response.setContentType("application/json; charset=utf-8");
            response.getWriter().write("{\"error\":\"payload_too_large\",\"message\":\"Тело запроса слишком большое\"}");
            response.getWriter().flush();
            return;
        }
        if (request.getContentLengthLong() < 0 && request.getContentType() != null) {
            // У потокового запроса длина становится известна только при чтении.
            request = new ContentCachingRequestWrapper(request, MAX_BODY_SIZE) {
                @Override
                protected void handleContentOverflow(int contentCacheLimit) {
                    throw new PayloadTooLargeException();
                }
            };
        }
        chain.doFilter(request, response);
    }
}
