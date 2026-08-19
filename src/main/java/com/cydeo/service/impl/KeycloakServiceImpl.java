package com.cydeo.service.impl;

import com.cydeo.config.KeycloakProperties;
import com.cydeo.dto.UserDTO;
import com.cydeo.exception.UserAlreadyExistsException;
import com.cydeo.exception.UserNotFoundException;
import com.cydeo.service.KeycloakService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.keycloak.adapters.springsecurity.token.KeycloakAuthenticationToken;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import javax.ws.rs.core.Response;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.List;

import static java.util.Arrays.asList;
import static org.keycloak.admin.client.CreatedResponseUtil.getCreatedId;

@Service
public class KeycloakServiceImpl implements KeycloakService {

    private static final HttpClient KEYCLOAK_HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private static final ObjectMapper KEYCLOAK_JSON = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final TypeReference<List<UserRepresentation>> USER_LIST_TYPE =
            new TypeReference<List<UserRepresentation>>() {};

    private final KeycloakProperties keycloakProperties;

    public KeycloakServiceImpl(KeycloakProperties keycloakProperties) {
        this.keycloakProperties = keycloakProperties;
    }

    @Override
    public String getAccessToken() {
        return "Bearer " + getAuthentication().getAccount().getKeycloakSecurityContext().getTokenString();
    }

    private KeycloakAuthenticationToken getAuthentication() {
        return (KeycloakAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
    }

    @Override
    public void userCreate(UserDTO userDTO) {

        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setTemporary(false);
        credential.setValue(userDTO.getPassword());

        UserRepresentation keycloakUser = new UserRepresentation();
        keycloakUser.setUsername(userDTO.getUserName());
        keycloakUser.setFirstName(userDTO.getFirstName());
        keycloakUser.setLastName(userDTO.getLastName());
        keycloakUser.setEmail(userDTO.getUserName());
        keycloakUser.setCredentials(asList(credential));
        keycloakUser.setEmailVerified(true);
        keycloakUser.setEnabled(true);

        try (Keycloak keycloak = getKeycloakInstance()) {

            RealmResource realmResource = keycloak.realm(keycloakProperties.getRealm());
            UsersResource usersResource = realmResource.users();

            try (Response result = usersResource.create(keycloakUser)) {
                int status = result.getStatus();
                if (status == 409) {
                    throw new UserAlreadyExistsException(
                            "User already exists in Keycloak. Remove the user in Keycloak (Users) or pick another email.");
                }
                if (status != 201) {
                    String detail = result.hasEntity() ? result.readEntity(String.class) : "";
                    throw new IllegalStateException("Keycloak user creation failed, HTTP " + status + ": " + detail);
                }

                String userId = getCreatedId(result);
                ClientRepresentation appClient = realmResource.clients()
                        .findByClientId(keycloakProperties.getClientId()).get(0);

                RoleRepresentation userClientRole = realmResource.clients().get(appClient.getId()) //
                        .roles().get(userDTO.getRole().getDescription()).toRepresentation();

                realmResource.users().get(userId).roles().clientLevel(appClient.getId())
                        .add(List.of(userClientRole));
            }
        }

    }

    @Override
    public void userUpdate(UserDTO userDTO) {

        try (Keycloak keycloak = getKeycloakInstance()) {

            RealmResource realmResource = keycloak.realm(keycloakProperties.getRealm());
            UsersResource usersResource = realmResource.users();

            List<UserRepresentation> userRepresentations = searchUsers(keycloak, userDTO.getUserName());

            if (userRepresentations.isEmpty()) {
                throw new UserNotFoundException("User does not exist.");
            }

            UserRepresentation keycloakUser = userRepresentations.get(0);

            updateRoles(realmResource, keycloakUser.getId(), userDTO.getRole().getDescription());

            keycloakUser.setFirstName(userDTO.getFirstName());
            keycloakUser.setLastName(userDTO.getLastName());

            if (userDTO.getPassword() != null && !userDTO.getPassword().isEmpty()) {
                updatePassword(usersResource, keycloakUser.getId(), userDTO.getPassword());
            }

            usersResource.get(keycloakUser.getId()).update(keycloakUser);

        }

    }

    @Override
    public void delete(String userName) {

        try (Keycloak keycloak = getKeycloakInstance()) {

            RealmResource realmResource = keycloak.realm(keycloakProperties.getRealm());
            UsersResource usersResource = realmResource.users();

            List<UserRepresentation> userRepresentations = searchUsers(keycloak, userName);
            String uid = userRepresentations.get(0).getId();

            usersResource.delete(uid);

        }

    }

    private Keycloak getKeycloakInstance() {
        return Keycloak.getInstance(
                keycloakProperties.getAuthServerUrl(),
                keycloakProperties.getMasterRealm(),
                keycloakProperties.getMasterUser(),
                keycloakProperties.getMasterUserPswd(),
                keycloakProperties.getMasterClient());
    }

    private List<UserRepresentation> searchUsers(Keycloak keycloak, String searchTerm) {
        URI uri = UriComponentsBuilder
                .fromHttpUrl(trimTrailingSlash(keycloakProperties.getAuthServerUrl()))
                .path("/admin/realms/{realm}/users")
                .queryParam("search", searchTerm)
                .buildAndExpand(keycloakProperties.getRealm())
                .toUri();

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + keycloak.tokenManager().getAccessTokenString())
                .GET()
                .build();

        try {
            HttpResponse<String> response = KEYCLOAK_HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Keycloak user search failed, HTTP " + response.statusCode()
                        + ": " + response.body());
            }
            return KEYCLOAK_JSON.readValue(response.body(), USER_LIST_TYPE);
        } catch (IOException e) {
            throw new IllegalStateException("Keycloak user search failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Keycloak user search interrupted", e);
        }
    }

    private static String trimTrailingSlash(String url) {
        if (url == null || url.length() <= 1) {
            return url;
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private void updateRoles(RealmResource realmResource, String userId, String role) {

        ClientRepresentation appClient = realmResource.clients()
                .findByClientId(keycloakProperties.getClientId()).get(0);

        String clientId = appClient.getId();

        List<RoleRepresentation> existingRoles = realmResource.users().get(userId)
                .roles().clientLevel(clientId).listEffective();
        existingRoles.forEach(existingRole -> realmResource.users().get(userId)
                .roles().clientLevel(clientId).remove(Collections.singletonList(existingRole)));

        RoleRepresentation userClientRole = realmResource.clients().get(clientId)
                .roles().get(role).toRepresentation();

        realmResource.users().get(userId).roles().clientLevel(clientId)
                .add(Collections.singletonList(userClientRole));

    }

    private void updatePassword(UsersResource usersResource, String userId, String newPassword) {

        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setTemporary(false);
        credential.setValue(newPassword);

        usersResource.get(userId).resetPassword(credential);

    }

}
