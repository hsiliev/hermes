package bg.hermes.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Security hardening: explicitly block multipart/form-data requests to disable file uploads.
 * This complements the property spring.servlet.multipart.enabled=false by rejecting such requests early.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DisableMultipartFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DisableMultipartFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String contentType = request.getContentType();
        if (contentType != null) {
            String ct = contentType.toLowerCase();
            if (ct.startsWith("multipart/")) {
                log.warn("Blocked multipart request: method={}, uri={}, contentType={}",
                        request.getMethod(), request.getRequestURI(), contentType);
                response.sendError(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE,
                        "File uploads are disabled on this server.");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
