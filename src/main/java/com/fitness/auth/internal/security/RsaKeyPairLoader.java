package com.fitness.auth.internal.security;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.util.StreamUtils;

/**
 * Loads the RS256 key pair used to sign and verify access tokens.
 *
 * <p>The keys are generated once with openssl and never committed; see the README. When they are
 * absent the loader produces an in-memory pair, but only while a development profile is active —
 * outside development a missing key is a startup failure, not a silent downgrade.
 */
@Slf4j
final class RsaKeyPairLoader {

    private RsaKeyPairLoader() {
    }

    record RsaKeyPair(RSAPublicKey publicKey, RSAPrivateKey privateKey) {
    }

    static RsaKeyPair load(AuthProperties properties, ResourceLoader resourceLoader, boolean development) {
        // docs/28 §28.6: base64 is the alternative for platforms with no writable filesystem. A
        // multi-line PEM does not survive an environment variable, so it is never accepted raw.
        if (!properties.usesKeyFiles()) {
            return new RsaKeyPair(
                    publicKeyFrom(decode(properties.publicKeyBase64(), "AUTH_PUBLIC_KEY_BASE64")),
                    privateKeyFrom(decode(properties.privateKeyBase64(), "AUTH_PRIVATE_KEY_BASE64")));
        }
        Resource privateKey = resourceLoader.getResource(location(properties.privateKeyPath()));
        Resource publicKey = resourceLoader.getResource(location(properties.publicKeyPath()));
        if (privateKey.exists() && publicKey.exists()) {
            return new RsaKeyPair(readPublicKey(publicKey), readPrivateKey(privateKey));
        }
        if (!development) {
            throw new IllegalStateException(
                    "Signing keys were not found at " + properties.privateKeyPath() + " and "
                            + properties.publicKeyPath() + ". Generate them with openssl; see the README.");
        }
        log.warn("""
                No RSA signing keys found at {} and {}. Generating an in-memory pair because a \
                development profile is active. Every issued token becomes invalid when this \
                application restarts. Generate real keys with openssl; see the README.""",
                properties.privateKeyPath(), properties.publicKeyPath());
        return generate();
    }

    static RsaKeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return new RsaKeyPair((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("RSA is not available in this JVM", exception);
        }
    }

    private static String location(String path) {
        return path.contains(":") ? path : "file:" + path;
    }

    private static RSAPrivateKey readPrivateKey(Resource resource) {
        return privateKeyFrom(pemBody(resource, "PRIVATE KEY"));
    }

    private static RSAPublicKey readPublicKey(Resource resource) {
        return publicKeyFrom(pemBody(resource, "PUBLIC KEY"));
    }

    private static RSAPrivateKey privateKeyFrom(byte[] encoded) {
        try {
            return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(encoded));
        } catch (NoSuchAlgorithmException | InvalidKeySpecException | ClassCastException exception) {
            throw new IllegalStateException(
                    "The private key must be an unencrypted PKCS#8 RSA key in PEM format", exception);
        }
    }

    private static RSAPublicKey publicKeyFrom(byte[] encoded) {
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(encoded));
        } catch (NoSuchAlgorithmException | InvalidKeySpecException | ClassCastException exception) {
            throw new IllegalStateException(
                    "The public key must be an X.509 RSA key in PEM format", exception);
        }
    }

    /** The variable name is named, never its contents: a key must not reach a log or an exception. */
    private static byte[] decode(String base64, String variable) {
        String body = base64.replaceAll("-----BEGIN [A-Z ]+-----", "")
                .replaceAll("-----END [A-Z ]+-----", "")
                .replaceAll("\\s", "");
        try {
            return Base64.getDecoder().decode(body);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    variable + " is not valid base64. Produce it with "
                            + "'base64 -w0 keys/app-private.pem'. See .env.example.");
        }
    }

    private static byte[] pemBody(Resource resource, String label) {
        String pem;
        try (InputStream stream = resource.getInputStream()) {
            pem = StreamUtils.copyToString(stream, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Signing key " + resource.getDescription() + " is unreadable", exception);
        }
        String body = pem.replaceAll("-----BEGIN [A-Z ]+-----", "")
                .replaceAll("-----END [A-Z ]+-----", "")
                .replaceAll("\\s", "");
        if (body.isEmpty()) {
            throw new IllegalStateException(
                    "Signing key " + resource.getDescription() + " contains no " + label + " body");
        }
        try {
            return Base64.getDecoder().decode(body);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Signing key " + resource.getDescription() + " is not valid base64 PEM", exception);
        }
    }
}
