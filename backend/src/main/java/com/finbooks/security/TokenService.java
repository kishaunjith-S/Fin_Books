package com.finbooks.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.finbooks.user.Role;

/**
 * Makes access tokens: signed JWTs that say who the user is, which organization they are
 * working in, and their role. Signed, not encrypted: anyone can read the claims (so no
 * secrets go in), but nobody can change them without the key.
 */
@Service
public class TokenService {

    static final String ORGANIZATION_CLAIM = "org";
    static final String ROLE_CLAIM = "role";

    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final Duration accessTokenLifetime;

    public TokenService(JwtEncoder jwtEncoder, Clock clock,
            @Value("${finbooks.jwt.access-token-minutes}") long accessTokenMinutes) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.accessTokenLifetime = Duration.ofMinutes(accessTokenMinutes);
    }

    public String createAccessToken(Long userId, Long organizationId, Role role) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER)
                .subject(String.valueOf(userId))       // "sub": who
                .claim(ORGANIZATION_CLAIM, organizationId)
                .claim(ROLE_CLAIM, role.name())     // for display only: the server reads the role from the database
                .issuedAt(now)
                .expiresAt(now.plus(accessTokenLifetime))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long accessTokenSeconds() {
        return accessTokenLifetime.toSeconds();
    }
}
