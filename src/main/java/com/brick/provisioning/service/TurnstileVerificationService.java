package com.brick.provisioning.service;

import com.brick.common.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * Optional Cloudflare Turnstile verification hook for public registration.
 * Disabled by default via brick.turnstile.enabled=false.
 * When enabled, fails closed on missing secret, missing token, timeout, or verification error.
 */
@Slf4j
@Service
public class TurnstileVerificationService {

    private final boolean enabled;
    private final String secretKey;
    private final String verifyUrl;
    private final RestClient restClient;

    public TurnstileVerificationService(
            @Value("${brick.turnstile.enabled:false}") boolean enabled,
            @Value("${brick.turnstile.secret-key:}") String secretKey,
            @Value("${brick.turnstile.verify-url:https://challenges.cloudflare.com/turnstile/v0/siteverify}") String verifyUrl) {
        this.enabled = enabled;
        this.secretKey = secretKey;
        this.verifyUrl = verifyUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public void verifyIfEnabled(String token, String remoteIp) {
        if (!enabled) {
            return;
        }
        if (secretKey == null || secretKey.isBlank()) {
            log.error("Turnstile is enabled but brick.turnstile.secret-key is not configured; rejecting registration (fail-closed)");
            throw new BadRequestException("Human verification is temporarily unavailable. Please try again later.");
        }
        if (token == null || token.isBlank()) {
            throw new BadRequestException("Human verification failed. Please complete the challenge and try again.");
        }
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("secret", secretKey);
            form.add("response", token.trim());
            if (remoteIp != null && !remoteIp.isBlank()) {
                form.add("remoteip", remoteIp);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> body = restClient.post()
                    .uri(verifyUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            boolean ok = body != null && Boolean.TRUE.equals(body.get("success"));
            if (!ok) {
                throw new BadRequestException("Human verification failed. Please try again.");
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Turnstile verification call failed (fail-closed): {}", ex.getMessage());
            throw new BadRequestException("Unable to verify human challenge. Please try again.");
        }
    }
}
