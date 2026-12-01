# Keycloak Custom Claims Proxy

A small Spring Boot application that acts only as an intermediary between your client and Keycloak. It does not store users, realms, clients, or attributes in a local database.

## Technology

- Java 17
- Spring Boot 3.3.2
- Maven
- Spring Web `RestTemplate`
- Controller and Service layers only
- No DTO classes and no database

## POC values from the guide

| Setting | Value |
|---|---|
| Keycloak realm | `custom-claim-realm` |
| OIDC client | `custom-claim-client` |
| User | `john.doe` |
| User attribute / claim | `Concierge Auths` |
| Attribute value | `CONCIERGE_55555_CUSTOM_APP` |
| Mapper | `concierge-auths-mapper` |
| Mapper destination | ID token only |

## 1. Configure Keycloak connection

Edit `src/main/resources/application.properties`, or set environment variables:

```properties
keycloak.server-url=http://localhost:8080
keycloak.admin.username=admin
keycloak.admin.password=admin
keycloak.admin.client-id=admin-cli
server.port=8090
```

Environment variable alternatives:

- `KEYCLOAK_SERVER_URL`
- `KEYCLOAK_ADMIN_USERNAME`
- `KEYCLOAK_ADMIN_PASSWORD`
- `KEYCLOAK_ADMIN_CLIENT_ID`

The administrator account must be able to obtain a token from the `master` realm and perform realm-management operations. The password grant must be enabled for the configured admin client in this POC setup.

## 2. Run from IntelliJ IDEA

1. Extract the ZIP.
2. Open the extracted `keycloak-custom-claims-proxy` folder in IntelliJ IDEA.
3. Allow IntelliJ to import the Maven project.
4. Make sure the project SDK is Java 17.
5. Start Keycloak at the configured URL (default `http://localhost:8080`).
6. Run `KeycloakProxyApplication.java`.
7. The Spring Boot API starts at `http://localhost:8090`.

You can also run from a terminal:

```bash
mvn spring-boot:run
```

Build a runnable JAR:

```bash
mvn clean package
java -jar target/keycloak-custom-claims-proxy-1.0.0.jar
```

## 3. How it works

```text
Your Client / Postman
        |
        v
Spring Boot Controller (port 8090)
        |
        v
KeycloakService
  - gets/caches admin access token
  - forwards Admin REST API calls
  - forwards user login request
        |
        v
Keycloak Server (port 8080)
```

- Admin API requests are sent to Keycloak with `Authorization: Bearer <admin-token>`.
- The service obtains the administrator token automatically and caches it until shortly before expiry.
- User login is sent to the realm token endpoint and does not use the administrator token.
- Keycloak response status and response body are passed back to the caller.
- The controller accepts plain `Map` request bodies. No DTO classes are used.

## 4. API endpoints

All URLs below are relative to `http://localhost:8090/api/keycloak`.

| Operation | Method | Spring Boot endpoint |
|---|---|---|
| Obtain admin token | POST | `/admin/token` |
| Create realm | POST | `/realms` |
| Read User Profile | GET | `/realms/{realm}/users/profile` |
| Update complete User Profile | PUT | `/realms/{realm}/users/profile` |
| Add/replace one User Profile attribute safely | POST | `/realms/{realm}/users/profile/attributes` |
| Create user | POST | `/realms/{realm}/users` |
| Find user by username | GET | `/realms/{realm}/users?username=john.doe&exact=true` |
| Read user | GET | `/realms/{realm}/users/{userId}` |
| Update user / set attribute | PUT | `/realms/{realm}/users/{userId}` |
| Create client | POST | `/realms/{realm}/clients` |
| Find client by clientId | GET | `/realms/{realm}/clients?clientId=custom-claim-client` |
| Create client scope | POST | `/realms/{realm}/client-scopes` |
| List client scopes | GET | `/realms/{realm}/client-scopes` |
| Create mapper | POST | `/realms/{realm}/client-scopes/{scopeId}/mappers` |
| List mappers | GET | `/realms/{realm}/client-scopes/{scopeId}/mappers` |
| Attach default scope | PUT | `/realms/{realm}/clients/{clientUuid}/default-client-scopes/{scopeId}` |
| List client default scopes | GET | `/realms/{realm}/clients/{clientUuid}/default-client-scopes` |
| Set user password | PUT | `/realms/{realm}/users/{userId}/reset-password` |
| Login test user | POST | `/realms/{realm}/login` |

The service forwards requests to the corresponding Keycloak Admin REST API endpoints. The `realm` path variable should be `custom-claim-realm`.

## 5. Run the end-to-end POC

An IntelliJ HTTP Client request file is included at `requests/keycloak-poc.http`. Open it in IntelliJ and execute requests in order.

The intended order is:

1. Obtain admin token (also performed automatically by the service for Admin API calls).
2. Create `custom-claim-realm`.
3. Read the realm User Profile, merge in the `Concierge Auths` attribute, and update the complete profile.
4. Create `john.doe`, then retrieve the user UUID.
5. Create `custom-claim-client`, then retrieve its internal UUID.
6. Update the user with `Concierge Auths = CONCIERGE_55555_CUSTOM_APP`.
7. Create a dedicated client scope.
8. Create `concierge-auths-mapper` in that scope.
9. Attach the scope to `custom-claim-client` as a default client scope.
10. Set the test user's password.
11. Log in and inspect the returned ID token.

### Important User Profile note

The User Profile endpoint returns the existing complete profile configuration. The project includes a convenience endpoint, `POST /realms/{realm}/users/profile/attributes`, which reads the current profile, adds or replaces the named attribute, preserves the other profile settings, and sends the merged configuration to Keycloak. You can still use the raw GET and PUT endpoints when you need full control.

### Expected ID token claim

```json
{
  "Concierge Auths": "CONCIERGE_55555_CUSTOM_APP"
}
```

The mapper flags are:

```json
{
  "id.token.claim": "true",
  "access.token.claim": "false",
  "userinfo.token.claim": "false"
}
```

## 6. Example calls

### Create realm

```http
POST http://localhost:8090/api/keycloak/realms
Content-Type: application/json

{
  "realm": "custom-claim-realm",
  "displayName": "Custom Claim Realm",
  "enabled": true
}
```

### Set the custom user attribute

```http
PUT http://localhost:8090/api/keycloak/realms/custom-claim-realm/users/USER_UUID
Content-Type: application/json

{
  "id": "USER_UUID",
  "username": "john.doe",
  "enabled": true,
  "attributes": {
    "Concierge Auths": ["CONCIERGE_55555_CUSTOM_APP"]
  }
}
```

When updating an existing user, send a complete user representation that preserves fields and attributes you do not want to change.

### User login

```http
POST http://localhost:8090/api/keycloak/realms/custom-claim-realm/login
Content-Type: application/json

{
  "client_id": "custom-claim-client",
  "username": "john.doe",
  "password": "YOUR_TEST_PASSWORD",
  "scope": "openid profile email"
}
```

## 7. Notes and limitations

- This is a POC intermediary, not a production identity-management gateway.
- The admin password grant and user password grant are included to match the supplied POC sequence. For production, prefer a confidential service account using `client_credentials` for administrative automation and a standard Authorization Code flow with PKCE for user sign-in.
- Do not expose the admin token endpoint or administrator credentials to untrusted clients.
- Restrict access to this Spring Boot application. It currently forwards admin-level operations and does not implement application-level authorization.
- Use HTTPS outside localhost.
- JWT payload decoding alone is not signature validation. A production client must validate signature, issuer, audience, and expiry using a trusted OIDC/JWT library.
- After changing the user's attribute or mapper, perform a fresh login to obtain a new ID token.
- The provided mapper console URL in the source guide is environment-specific and may only work in the Keycloak instance where that mapper exists.
