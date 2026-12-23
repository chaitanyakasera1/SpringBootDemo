package com.auth.service.auth_service.security;

import com.auth.service.auth_service.model.User;
import com.auth.service.auth_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Locale;

@Service
@RequiredArgsConstructor
//Q. what/howmany arguments will be registered here as required , is there any no argument registry as well
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository userRepository;


    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(username.toLowerCase(Locale.ROOT).trim())
                .orElseThrow(
                        () -> new UsernameNotFoundException(
                                "User not found with email: " + username
                        )
                );
        return new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                user.getPassword(),
                //Q. what this collections for?
                //Q. what happen when user have multiple login type
                // what process change will be there and how much change will i have to do?
                Collections.singletonList(
                        new SimpleGrantedAuthority(
                                user.getRole().name()
                        )
                )
        );
    }
}
