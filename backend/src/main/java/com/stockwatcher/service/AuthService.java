package com.stockwatcher.service;

import com.stockwatcher.domain.AppUser;
import com.stockwatcher.dto.AuthRequest;
import com.stockwatcher.dto.AuthUserResponse;
import com.stockwatcher.repository.AppUserRepository;
import com.stockwatcher.repository.MarketEventRepository;
import com.stockwatcher.repository.NotificationDeliveryLogRepository;
import com.stockwatcher.repository.StockTargetRepository;
import com.stockwatcher.repository.ThemeWatchRepository;
import jakarta.transaction.Transactional;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;

@Service
public class AuthService {
    private final AppUserRepository userRepository;
    private final StockTargetRepository stockTargetRepository;
    private final ThemeWatchRepository themeWatchRepository;
    private final MarketEventRepository marketEventRepository;
    private final NotificationDeliveryLogRepository notificationDeliveryLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    public AuthService(
            AppUserRepository userRepository,
            StockTargetRepository stockTargetRepository,
            ThemeWatchRepository themeWatchRepository,
            MarketEventRepository marketEventRepository,
            NotificationDeliveryLogRepository notificationDeliveryLogRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager
    ) {
        this.userRepository = userRepository;
        this.stockTargetRepository = stockTargetRepository;
        this.themeWatchRepository = themeWatchRepository;
        this.marketEventRepository = marketEventRepository;
        this.notificationDeliveryLogRepository = notificationDeliveryLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
    }

    @Transactional
    public AuthUserResponse register(AuthRequest request, HttpServletRequest servletRequest) {
        String username = normalizeUsername(request.username());
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("이미 사용 중인 아이디입니다.");
        }
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setDisplayName(firstNonBlank(request.displayName(), username));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        AppUser saved = userRepository.save(user);
        if (userRepository.count() == 1) {
            stockTargetRepository.assignOwnerToUnowned(saved);
            themeWatchRepository.assignOwnerToUnowned(saved);
            marketEventRepository.assignOwnerToUnowned(saved);
            notificationDeliveryLogRepository.assignOwnerToUnowned(saved);
        }
        authenticate(username, request.password(), servletRequest);
        return response(saved);
    }

    public AuthUserResponse login(AuthRequest request, HttpServletRequest servletRequest) {
        String username = normalizeUsername(request.username());
        authenticate(username, request.password(), servletRequest);
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
        return response(user);
    }

    public AuthUserResponse response(AppUser user) {
        return new AuthUserResponse(user.getId(), user.getUsername(), user.getDisplayName());
    }

    private void authenticate(String username, String password, HttpServletRequest servletRequest) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(username, password)
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        servletRequest.getSession(true).setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                context
        );
    }

    private String normalizeUsername(String username) {
        String normalized = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("[a-z0-9._@\\-]{3,80}")) {
            throw new IllegalArgumentException("아이디는 영문, 숫자, 점, 밑줄, 하이픈, @를 포함해 3자 이상이어야 합니다.");
        }
        return normalized;
    }

    private String firstNonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
