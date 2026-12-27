package dev.archivo.plus;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

final class ChatGptSession {
    private static final String DYNAMIC_CLIENT = "dynamic_agent_client";
    private static final String PLAN_SCOPE = "chatgpt.tokens.use.direct";
    private static final String REQUESTED_SCOPES = "openid profile email offline_access resource.invoke " + PLAN_SCOPE;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> TERMINAL_REFRESH_ERRORS = Set.of("invalid_grant", "invalid_refresh_token",
            "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused");
    private final SessionStore store;

    ChatGptSession(SessionStore store) {
        this.store = store;
    }

    boolean hasSession() throws Exception {
        return store.load().has("access_token");
    }

    synchronized void signIn(Consumer<String> openBrowser) throws Exception {
        JSONObject previous = store.load();
        String existingClient = previous.optString("client_id");
        String state = randomValue();
        String nonce = randomValue();
        String verifier = randomValue();
        String challenge = encode(MessageDigest.getInstance("SHA-256")
                .digest(verifier.getBytes(StandardCharsets.US_ASCII)));

        try (Loopback callback = new Loopback()) {
            Map<String, String> authorize = new LinkedHashMap<>();
            authorize.put("client_id", existingClient.isEmpty() ? DYNAMIC_CLIENT : existingClient);
            if (existingClient.isEmpty()) authorize.put("agent_name_hint", "Archivo");
            authorize.put("ext_agent_host_id", store.hostId());
            authorize.put("response_type", "code");
            authorize.put("redirect_uri", callback.redirectUri());
            authorize.put("scope", REQUESTED_SCOPES);
            authorize.put("resource", OpenAi.API);
            authorize.put("state", state);
            authorize.put("nonce", nonce);
            authorize.put("code_challenge_method", "S256");
            authorize.put("code_challenge", challenge);
            // Request consent again only after the user explicitly retries a login without an inference grant.
            if (previous.optBoolean("consent_required")) authorize.put("prompt", "consent");
            openBrowser.accept(OpenAi.AUTH + "/api/accounts/authorize?" + OpenAi.query(authorize));

            Map<String, String> reply = callback.await(state);
            String code = reply.get("code");
            if (code == null || code.trim().isEmpty()) throw new OpenAi.Failure("ChatGPT sign-in was declined or canceled.");
            String client = reply.getOrDefault("client_id", existingClient);
            if (client.isEmpty() || client.equals(DYNAMIC_CLIENT)
                    || (!existingClient.isEmpty() && !existingClient.equals(client))) {
                throw new OpenAi.Failure("OpenAI did not return the expected client registration.");
            }
            JSONObject tokens = OpenAi.form(OpenAi.TOKEN, Map.of(
                    "grant_type", "authorization_code", "client_id", client, "code", code,
                    "code_verifier", verifier, "redirect_uri", callback.redirectUri(), "resource", OpenAi.API));
            String idToken = tokens.getString("id_token");
            JWTClaimsSet identity = verifyIdentity(idToken, client, nonce);
            if (previous.has("subject") && !previous.getString("subject").equals(identity.getSubject())) {
                throw new OpenAi.Failure("This sign-in returned a different ChatGPT account.");
            }

            JSONObject registration = new JSONObject().put("client_id", client).put("subject", identity.getSubject());
            if (!hasPlanScope(tokens.optString("scope"))) {
                store.save(registration.put("consent_required", true));
                throw new OpenAi.Failure("Signed in, but plan usage was not authorized. Try again and approve plan usage.");
            }
            store.save(withTokens(registration.put("id_token", idToken), tokens, tokens.getString("scope")));
        }
    }

    synchronized String bearer() throws Exception {
        JSONObject previous = store.load();
        String current = previous.optString("access_token");
        String scope = previous.optString("scope");
        if (current.isEmpty() || !hasPlanScope(scope)) {
            throw new OpenAi.Failure("Sign in and approve ChatGPT plan usage first.");
        }
        if (previous.optLong("expires_at") - System.currentTimeMillis() > 60_000) return current;

        JSONObject next;
        try {
            next = OpenAi.form(OpenAi.TOKEN, Map.of("grant_type", "refresh_token",
                    "client_id", previous.getString("client_id"), "refresh_token", previous.getString("refresh_token"),
                    "resource", OpenAi.API));
        } catch (OpenAi.Failure failure) {
            if (TERMINAL_REFRESH_ERRORS.contains(failure.code)) store.save(registration(previous));
            throw failure;
        }
        String nextScope = next.optString("scope", scope);
        if (!hasPlanScope(nextScope)) {
            store.save(registration(previous).put("consent_required", true));
            throw new OpenAi.Failure("ChatGPT plan usage is no longer authorized. Sign in again.");
        }
        // Refresh changes the bearer credentials. Keep the already verified account identity.
        store.save(withTokens(previous, next, nextScope));
        return next.getString("access_token");
    }

    synchronized boolean disconnect() throws Exception {
        JSONObject previous = store.load();
        boolean revoked = true;
        if (previous.has("refresh_token")) {
            try {
                JSONObject discovery = OpenAi.get(OpenAi.DISCOVERY, null);
                OpenAi.revoke(OpenAi.authEndpoint(discovery, "revocation_endpoint"),
                        previous.getString("refresh_token"), previous.getString("client_id"));
            } catch (Exception failure) {
                revoked = false;
            }
        }
        if (previous.has("client_id")) store.save(registration(previous));
        return revoked;
    }

    private static JSONObject registration(JSONObject previous) throws Exception {
        return new JSONObject().put("client_id", previous.getString("client_id"))
                .put("subject", previous.getString("subject"));
    }

    private static JSONObject withTokens(JSONObject record, JSONObject tokens, String scope) throws Exception {
        long lifetime = tokens.getLong("expires_in");
        String bearer = tokens.getString("access_token");
        String refresh = tokens.getString("refresh_token");
        if (lifetime <= 0 || lifetime > 86_400 || bearer.isEmpty() || refresh.isEmpty()
                || !"Bearer".equalsIgnoreCase(tokens.optString("token_type"))) {
            throw new OpenAi.Failure("OpenAI did not return a usable renewable session.");
        }
        return record.put("access_token", bearer).put("refresh_token", refresh).put("scope", scope)
                .put("expires_at", System.currentTimeMillis() + lifetime * 1000L);
    }

    private static JWTClaimsSet verifyIdentity(String token, String client, String nonce) throws Exception {
        SignedJWT signed = SignedJWT.parse(token);
        String kid = signed.getHeader().getKeyID();
        if (!JWSAlgorithm.RS256.equals(signed.getHeader().getAlgorithm()) || kid == null || kid.isEmpty()) {
            throw new OpenAi.Failure("The ChatGPT identity token used an unexpected signing configuration.");
        }
        JSONObject discovery = OpenAi.get(OpenAi.DISCOVERY, null);
        JWKSet keys = JWKSet.parse(OpenAi.get(OpenAi.authEndpoint(discovery, "jwks_uri"), null).toString());
        JWK key = keys.getKeyByKeyId(kid);
        if (!(key instanceof RSAKey) || !signed.verify(new RSASSAVerifier(((RSAKey) key).toRSAPublicKey()))) {
            throw new OpenAi.Failure("Could not verify the ChatGPT identity token.");
        }
        JWTClaimsSet claims = signed.getJWTClaimsSet();
        String authorizedParty = claims.getStringClaim("azp");
        if (!OpenAi.AUTH.equals(claims.getIssuer()) || !claims.getAudience().contains(client)
                || (authorizedParty != null && !client.equals(authorizedParty))
                || (claims.getAudience().size() > 1 && !client.equals(authorizedParty))
                || claims.getExpirationTime() == null || !claims.getExpirationTime().after(new Date())
                || !nonce.equals(claims.getStringClaim("nonce"))
                || claims.getSubject() == null || claims.getSubject().isEmpty()) {
            throw new OpenAi.Failure("The ChatGPT identity token did not match this sign-in.");
        }
        return claims;
    }

    private static boolean hasPlanScope(String scope) {
        var scopes = Arrays.asList(scope.trim().split("\\s+"));
        return scopes.contains(PLAN_SCOPE) && scopes.contains("resource.invoke");
    }

    private static String randomValue() {
        byte[] value = new byte[32];
        RANDOM.nextBytes(value);
        return encode(value);
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
