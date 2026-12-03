package com.campustrace.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Date;

@Service
public class JwtService {

    private final Algorithm algorithm;
    private final JWTVerifier verifier;
    private final long expirationMs;

    public JwtService(
            @Value("${campustrace.jwt.secret:default_dev_secret}") String secret,
            @Value("${campustrace.jwt.expiration-ms:2592000000}") long expirationMs
    ) {
        String effectiveSecret = (secret == null || secret.isEmpty()) ? "default_dev_secret" : secret;
        this.algorithm = Algorithm.HMAC256(effectiveSecret);
        this.verifier = JWT.require(this.algorithm).build();
        this.expirationMs = expirationMs;
    }

    public String generateToken(String userId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        return JWT.create()
                .withClaim("id", userId)
                .withIssuedAt(now)
                .withExpiresAt(expiry)
                .sign(algorithm);
    }

    public String extractUserId(String token) {
        DecodedJWT jwt = verifier.verify(token);
        return jwt.getClaim("id").asString();
    }
}
