package app.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// Отсекаем совсем большие тела до того, как их начнут парсить.
// В первом задании лимит был в Json.readAll, здесь для этого нужен фильтр.
@Component
public class PayloadSizeFilter extends OncePerRequestFilter {

    private static final long MAX_BODY_SIZE = 1_000_000;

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
        chain.doFilter(request, response);
    }
}
