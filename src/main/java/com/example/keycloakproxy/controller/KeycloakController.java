package com.example.keycloakproxy.controller;

import com.example.keycloakproxy.service.KeycloakService;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/keycloak")
public class KeycloakController {

    private final KeycloakService keycloakService;

    public KeycloakController(KeycloakService keycloakService) {
        this.keycloakService = keycloakService;
    }

    // 1. Obtain/cause refresh of the administrator token
    @PostMapping("/admin/token")
    public ResponseEntity<String> adminToken() {
        return keycloakService.getAdminTokenResponse();
    }

    // 2. Create realm
    @PostMapping("/realms")
    public ResponseEntity<String> createRealm(@RequestBody Map<String, Object> body) {
        return admin(HttpMethod.POST, "/admin/realms", body);
    }

    // 3. Get and update realm User Profile configuration
    @GetMapping("/realms/{realm}/users/profile")
    public ResponseEntity<String> getUserProfile(@PathVariable String realm) {
        return admin(HttpMethod.GET, "/admin/realms/" + realm + "/users/profile", null);
    }

    @PutMapping("/realms/{realm}/users/profile")
    public ResponseEntity<String> updateUserProfile(@PathVariable String realm,
                                                    @RequestBody Map<String, Object> body) {
        return admin(HttpMethod.PUT, "/admin/realms/" + realm + "/users/profile", body);
    }

    // Convenience endpoint: merge one attribute into the existing User Profile without losing other attributes.
    @PostMapping("/realms/{realm}/users/profile/attributes")
    public ResponseEntity<String> addUserProfileAttribute(@PathVariable String realm,
                                                          @RequestBody Map<String, Object> attribute) {
        return keycloakService.addUserProfileAttribute(realm, attribute);
    }

    // 4. Create user and find user by username
    @PostMapping("/realms/{realm}/users")
    public ResponseEntity<String> createUser(@PathVariable String realm,
                                             @RequestBody Map<String, Object> body) {
        return admin(HttpMethod.POST, "/admin/realms/" + realm + "/users", body);
    }

    @GetMapping("/realms/{realm}/users")
    public ResponseEntity<String> findUsers(@PathVariable String realm,
                                            @RequestParam String username,
                                            @RequestParam(defaultValue = "true") boolean exact) {
        String encodedUsername = URLEncoder.encode(username, StandardCharsets.UTF_8);
        String path = "/admin/realms/" + realm + "/users?username=" + encodedUsername + "&exact=" + exact;
        return admin(HttpMethod.GET, path, null);
    }

    @GetMapping("/realms/{realm}/users/{userId}")
    public ResponseEntity<String> getUser(@PathVariable String realm, @PathVariable String userId) {
        return admin(HttpMethod.GET, "/admin/realms/" + realm + "/users/" + userId, null);
    }

    // 5. Create OIDC client and find it by clientId
    @PostMapping("/realms/{realm}/clients")
    public ResponseEntity<String> createClient(@PathVariable String realm,
                                               @RequestBody Map<String, Object> body) {
        return admin(HttpMethod.POST, "/admin/realms/" + realm + "/clients", body);
    }

    @GetMapping("/realms/{realm}/clients")
    public ResponseEntity<String> findClients(@PathVariable String realm,
                                              @RequestParam String clientId) {
        String encodedClientId = URLEncoder.encode(clientId, StandardCharsets.UTF_8);
        return admin(HttpMethod.GET,
                "/admin/realms/" + realm + "/clients?clientId=" + encodedClientId, null);
    }

    // 6. Set custom attribute on a user (send the complete user representation as required by Keycloak)
    @PutMapping("/realms/{realm}/users/{userId}")
    public ResponseEntity<String> updateUser(@PathVariable String realm,
                                             @PathVariable String userId,
                                             @RequestBody Map<String, Object> body) {
        return admin(HttpMethod.PUT, "/admin/realms/" + realm + "/users/" + userId, body);
    }

    // 7. Create/list client scopes and create/list protocol mappers
    @PostMapping("/realms/{realm}/client-scopes")
    public ResponseEntity<String> createClientScope(@PathVariable String realm,
                                                    @RequestBody Map<String, Object> body) {
        return admin(HttpMethod.POST, "/admin/realms/" + realm + "/client-scopes", body);
    }

    @GetMapping("/realms/{realm}/client-scopes")
    public ResponseEntity<String> getClientScopes(@PathVariable String realm) {
        return admin(HttpMethod.GET, "/admin/realms/" + realm + "/client-scopes", null);
    }

    @PostMapping("/realms/{realm}/client-scopes/{scopeId}/mappers")
    public ResponseEntity<String> createMapper(@PathVariable String realm,
                                               @PathVariable String scopeId,
                                               @RequestBody Map<String, Object> body) {
        return admin(HttpMethod.POST,
                "/admin/realms/" + realm + "/client-scopes/" + scopeId + "/protocol-mappers/models", body);
    }

    @GetMapping("/realms/{realm}/client-scopes/{scopeId}/mappers")
    public ResponseEntity<String> getMappers(@PathVariable String realm, @PathVariable String scopeId) {
        return admin(HttpMethod.GET,
                "/admin/realms/" + realm + "/client-scopes/" + scopeId + "/protocol-mappers/models", null);
    }

    // 8. Attach dedicated client scope to the client and verify it
    @PutMapping("/realms/{realm}/clients/{clientUuid}/default-client-scopes/{scopeId}")
    public ResponseEntity<String> attachDefaultScope(@PathVariable String realm,
                                                     @PathVariable String clientUuid,
                                                     @PathVariable String scopeId) {
        return admin(HttpMethod.PUT,
                "/admin/realms/" + realm + "/clients/" + clientUuid + "/default-client-scopes/" + scopeId, null);
    }

    @GetMapping("/realms/{realm}/clients/{clientUuid}/default-client-scopes")
    public ResponseEntity<String> getDefaultScopes(@PathVariable String realm,
                                                    @PathVariable String clientUuid) {
        return admin(HttpMethod.GET,
                "/admin/realms/" + realm + "/clients/" + clientUuid + "/default-client-scopes", null);
    }

    // 9. Set password for the test user
    @PutMapping("/realms/{realm}/users/{userId}/reset-password")
    public ResponseEntity<String> resetPassword(@PathVariable String realm,
                                                @PathVariable String userId,
                                                @RequestBody Map<String, Object> body) {
        return admin(HttpMethod.PUT,
                "/admin/realms/" + realm + "/users/" + userId + "/reset-password", body);
    }

    // 10. User login to obtain ID and access tokens
    @PostMapping("/realms/{realm}/login")
    public ResponseEntity<String> userLogin(@PathVariable String realm,
                                            @RequestBody Map<String, String> body) {
        return keycloakService.userLogin(realm, body);
    }

    private ResponseEntity<String> admin(HttpMethod method, String path, Object body) {
        return keycloakService.adminRequest(method, path, body);
    }
}
