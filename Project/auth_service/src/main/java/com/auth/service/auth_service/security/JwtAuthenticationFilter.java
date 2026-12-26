package com.auth.service.auth_service.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

/***
 * Purpose of this class?
 *
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final HandlerExceptionResolver handlerExceptionResolver;


    /***
     * thjis is the jwt extraction a nd validation block
     * @param request
     * @param response
     * @param filterChain
     * @throws ServletException
     * @throws IOException
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        try {

            final String authHeader = request.getHeader("Authorization");
            final String absolutePrefixInToken = "Bearer ";
            //1. If no bearer token is present then it will pass request along the filter chain
            // in the filter chain i already have defined certain endpoints that are allowed without token
            if (authHeader == null || !authHeader.startsWith(absolutePrefixInToken)) {
                filterChain.doFilter(request, response);
                return;
            }

            //2. extract raw token after "Bearer "(7 characters)
            final String jwt = authHeader.substring(absolutePrefixInToken.length());
            final String userEmail = jwtService.extractUserName(jwt);

            // if email is extracted and user is not yet authenticated in this request
            if (userEmail != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails details = this.userDetailsService.loadUserByUsername(userEmail);

                if (jwtService.isTokenValid(jwt, details)) {
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                            details,
                            null,
                            details.getAuthorities()
                    );
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                    // 4. Mark request as authenticated for Spring Security
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }
            filterChain.doFilter(request, response);

        } catch (Exception ex) {
            handlerExceptionResolver.resolveException(request, response, null, ex);
        }
    }
}
