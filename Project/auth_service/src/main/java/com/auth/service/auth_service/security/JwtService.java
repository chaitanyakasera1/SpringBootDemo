package com.auth.service.auth_service.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/***
 * This class will handle token generation , parsing  and validation
 */
@Service
public class JwtService {
    /***
     * This will bring secret from stored application.yaml
     */
    @Value("${spring.jwt.secret}")
    private String secretKey;

    /***
     * This will bring expirationTime from stored application.yaml
     */
    @Value("${spring.jwt.expiration-ms}")
    private long jwtExpirationMs;

    

    //region token generator
    /****
     *
     * @param userDetails
     * @return
     */
    public String generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    /**
     * Generates a signed JWT for the given user, including any custom claims.
     *
     * @param extraClaims additional key-value pairs to include in the token payload
     *                    (e.g., role, userId). Must not contain sensitive data.
     * @param userDetails authenticated user whose username is set as the token subject ({@code sub})
     * @return the compact, signed JWT string
     */
    private String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        Date now = new Date();
        return Jwts
                .builder()
                .claims(extraClaims)
                .subject(userDetails.getUsername())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + jwtExpirationMs))
                .signWith(getSignInKey())
                .compact();
    }

    //endregion



    // region token data fetcher

    // Extract email(Subject) from JWT
    public String extractUserName(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    /***
     * Checks for a valid token that belongs to a user
     * @param token
     * @param userDetails
     * @return
     */
    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUserName(token);
        return username.equals(userDetails.getUsername()) && !isTokenExpired(token);
    }

    /***
     * This will fetch expiry from token and then compares with date
     * best example for one task per function
     * @param token
     * @return
     */
    public boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    /***
     * This will ask extractClaim() to provide expiry date
     * @param token
     * @return
     */
    private Date extractExpiration(String token) {
        // extract calim function will do 1 thing that it would fetch claims from token then it would call getExpiry function on that claim
        return extractClaim(token, Claims::getExpiration);
    }

    //endregion


    //region helper methods

    /***
     * This method will extract individual claim from the token
     * @param token
     * @param claimResolver
     * @return
     * @param <T>
     */
    private <T> T extractClaim(String token, Function<Claims, T> claimResolver) {
        final Claims claims = extractAllClaims(token);
        return claimResolver.apply(claims);
    }


    /***
     * this method will bring payload to claims object
     * Payload contains User identity(email), issued time: iat , expiry time : exp
     * and payload is decodable by anyone who decodes base64
     * @param token
     * @return
     */
    private Claims extractAllClaims(String token) {
        return Jwts
                .parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /***
     * Sign in key is secret key all bytes encrypted
     * @return
     */
    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
    //endregion
}
