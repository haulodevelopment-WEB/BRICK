package com.brick.config;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.LinkedHashMap;
import java.util.Map;

@Controller
public class CustomErrorController implements ErrorController {

    @RequestMapping("/error")
    public Object handleError(HttpServletRequest request, HttpServletResponse response) {
        Object statusAttr = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int statusCode = 500;
        if (statusAttr != null) {
            try {
                statusCode = Integer.parseInt(statusAttr.toString());
            } catch (NumberFormatException ignored) {
                statusCode = 500;
            }
        }

        Object uriAttr = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        String originalUri = uriAttr != null ? uriAttr.toString() : "";
        String accept = request.getHeader("Accept");
        boolean isApiRequest = originalUri.startsWith("/api/")
                || (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE)
                && !accept.contains(MediaType.TEXT_HTML_VALUE));

        if (isApiRequest) {
            HttpStatus status = HttpStatus.resolve(statusCode);
            if (status == null) {
                status = HttpStatus.INTERNAL_SERVER_ERROR;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", status.value());
            body.put("error", status.getReasonPhrase());
            body.put("path", originalUri);
            return ResponseEntity.status(status).body(body);
        }

        if (statusCode == HttpStatus.NOT_FOUND.value()) {
            response.setStatus(HttpStatus.NOT_FOUND.value());
            return "forward:/pages/error/404.html";
        }

        int resolvedStatus = HttpStatus.resolve(statusCode) != null
                ? statusCode
                : HttpStatus.INTERNAL_SERVER_ERROR.value();
        response.setStatus(resolvedStatus);
        return "forward:/pages/error/500.html?status=" + resolvedStatus;
    }
}
