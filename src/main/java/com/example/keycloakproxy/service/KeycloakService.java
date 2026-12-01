package com.example.keycloakproxy.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;

@Service
public class KeycloakService {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${keycloak.server-url}")
    private String keycloakServerUrl;

    @Value("${keycloak.admin.username}")
    private String adminUsername;

    @Value("${keycloak.admin.password}")
    private String adminPassword;

    @Value("${keycloak.admin.client-id:admin-cli}")
    private String adminClientId;

    private volatile String cachedAdminToken;
    private volatile Instant adminTokenExpiresAt = Instant.EPOCH;

    /**
     * Gets an administrator access token from the master realm.
     * The token is cached until shortly before its expiry.
     */
    public ResponseEntity<String> getAdminTokenResponse() {
        String token = getAdminAccessToken();
        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(objectMapper.writeValueAsString(Map.of("access_token", token)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to create administrator token response.", ex);
        }
    }

    /**
     * Adds or replaces one attribute in the existing User Profile configuration.
     * This avoids accidentally overwriting the realm's other profile attributes.
     */
    public ResponseEntity<String> addUserProfileAttribute(String realm, Map<String, Object> attribute) {
        String profilePath = "/admin/realms/" + realm + "/users/profile";
        ResponseEntity<String> current = adminRequest(HttpMethod.GET, profilePath, null);
        if (!current.getStatusCode().is2xxSuccessful() || current.getBody() == null) {
            return current;
        }

        try {
            com.fasterxml.jackson.databind.node.ObjectNode profile =
                    (com.fasterxml.jackson.databind.node.ObjectNode) objectMapper.readTree(current.getBody());
            com.fasterxml.jackson.databind.node.ArrayNode attributes = profile.withArray("attributes");

            String attributeName = String.valueOf(attribute.get("name"));
            for (int i = attributes.size() - 1; i >= 0; i--) {
                if (attributeName.equals(attributes.get(i).path("name").asText())) {
                    attributes.remove(i);
                }
            }
            attributes.add(objectMapper.valueToTree(attribute));

            return adminRequest(HttpMethod.PUT, profilePath, profile);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to merge attribute into Keycloak User Profile.", ex);
        }
    }

    private String getAdminAccessToken() {
        if (cachedAdminToken != null && Instant.now().isBefore(adminTokenExpiresAt)) {
            return cachedAdminToken;
        }

        synchronized (this) {
            if (cachedAdminToken != null && Instant.now().isBefore(adminTokenExpiresAt)) {
                return cachedAdminToken;
            }

            String url = keycloakServerUrl + "/realms/master/protocol/openid-connect/token";
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "password");
            form.add("client_id", adminClientId);
            form.add("username", adminUsername);
            form.add("password", adminPassword);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            try {
                ResponseEntity<String> response = restTemplate.exchange(
                        url, HttpMethod.POST, new HttpEntity<>(form, headers), String.class);

                JsonNode json = objectMapper.readTree(response.getBody());
                String token = json.path("access_token").asText(null);
                if (token == null || token.isBlank()) {
                    throw new IllegalStateException("Keycloak token response did not contain access_token.");
                }

                long expiresIn = json.path("expires_in").asLong(60);
                cachedAdminToken = token;
                adminTokenExpiresAt = Instant.now().plusSeconds(Math.max(10, expiresIn - 30));
                return token;
            } catch (HttpStatusCodeException ex) {
                throw new IllegalStateException(
                        "Unable to obtain Keycloak administrator token. Keycloak returned "
                                + ex.getStatusCode() + ": " + ex.getResponseBodyAsString(), ex);
            } catch (Exception ex) {
                throw new IllegalStateException("Unable to read Keycloak administrator token response.", ex);
            }
        }
    }

    /**
     * Forwards an Admin REST API request to Keycloak using the cached administrator token.
     */
    public ResponseEntity<String> adminRequest(HttpMethod method, String path, Object body) {
        String url = keycloakServerUrl + path;

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(getAdminAccessToken());
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }

        HttpEntity<?> entity = new HttpEntity<>(body, headers);

        try {
            return restTemplate.exchange(url, method, entity, String.class);
        } catch (HttpStatusCodeException ex) {
            HttpHeaders responseHeaders = new HttpHeaders();
            if (ex.getResponseHeaders() != null) {
                responseHeaders.putAll(ex.getResponseHeaders());
            }
            return new ResponseEntity<>(ex.getResponseBodyAsString(), responseHeaders, ex.getStatusCode());
        }
    }

    /**
     * Logs a user into the target realm. This call intentionally does not use the administrator token.
     * The client must have Direct Access Grants enabled for this POC password-grant flow.
     */
    public ResponseEntity<String> userLogin(String realm, Map<String, String> request) {
        String url = keycloakServerUrl + "/realms/" + realm + "/protocol/openid-connect/token";

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", request.getOrDefault("grant_type", "password"));
        form.add("client_id", request.get("client_id"));
        form.add("username", request.get("username"));
        form.add("password", request.get("password"));
        form.add("scope", request.getOrDefault("scope", "openid profile email"));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        try {
            return restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(form, headers), String.class);
        } catch (HttpStatusCodeException ex) {
            HttpHeaders responseHeaders = new HttpHeaders();
            if (ex.getResponseHeaders() != null) {
                responseHeaders.putAll(ex.getResponseHeaders());
            }
            return new ResponseEntity<>(ex.getResponseBodyAsString(), responseHeaders, ex.getStatusCode());
        }
    }
}
