package com.wallet.security;

import com.wallet.model.Account;
import com.wallet.model.User;
import com.wallet.repository.AccountRepository;
import com.wallet.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Map;

@Component
public class OAuth2LoginSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final JwtService jwtService;
    private final String frontendBaseUrl;

    public OAuth2LoginSuccessHandler(UserRepository userRepository,
                                     AccountRepository accountRepository,
                                     JwtService jwtService,
                                     @Value("${app.frontend.base-url}") String frontendBaseUrl) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.jwtService = jwtService;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @Override
    @Transactional
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        OAuth2User oauthUser = (OAuth2User) authentication.getPrincipal();
        String email = oauthUser.getAttribute("email");
        String name = oauthUser.getAttribute("name");
        String sub = oauthUser.getAttribute("sub");

        User user = userRepository.findByEmail(email).orElseGet(() -> {
            User u = User.builder()
                    .email(email)
                    .name(name != null ? name : email)
                    .oauthProvider("google")
                    .oauthId(sub)
                    .role("USER")
                    .build();
            User saved = userRepository.save(u);
            Account account = Account.builder()
                    .userId(saved.getId())
                    .currency("USD")
                    .balance(BigDecimal.ZERO)
                    .build();
            accountRepository.save(account);
            return saved;
        });

        String token = jwtService.generateToken(user.getId().toString(),
                Map.of("email", user.getEmail(), "role", user.getRole()));
        String refresh = jwtService.generateRefreshToken(user.getId().toString());

        String redirect = frontendBaseUrl + "/oauth-callback?token=" + token + "&refresh=" + refresh;
        getRedirectStrategy().sendRedirect(request, response, redirect);
    }
}
