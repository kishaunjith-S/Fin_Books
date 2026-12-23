package com.finbooks.security;

/**
 * Reply to sign-up, login and refresh. The access token goes in the "Authorization: Bearer"
 * header of later requests. The refresh token is NOT here: it is in an httpOnly cookie,
 * where page scripts cannot read it.
 */
public record AuthResponse(String accessToken, String tokenType, long expiresIn, CurrentUserResponse user) {
}
