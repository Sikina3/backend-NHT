package com.ansimue.nht.security;

import com.ansimue.nht.entities.UserEntity;
import com.ansimue.nht.model.Role;
import com.ansimue.nht.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Vérifie le jeton Bearer et le rôle admin pour toutes les routes /api/admin/**.
 * Place l'id de l'admin courant dans l'attribut de requête "adminId".
 */
@Component
public class AdminAuthInterceptor implements HandlerInterceptor {

    public static final String ADMIN_ID_ATTRIBUTE = "adminId";

    private final AdminTokenService tokenService;
    private final UserRepository userRepository;

    public AdminAuthInterceptor(AdminTokenService tokenService, UserRepository userRepository) {
        this.tokenService = tokenService;
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton administrateur requis");
        }
        String token = header.substring(7).trim();
        Long userId = tokenService.verifyToken(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton administrateur invalide ou expiré"));
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Administrateur introuvable"));
        if (user.getRole() != Role.admin && !user.isAdmin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès réservé aux administrateurs");
        }
        request.setAttribute(ADMIN_ID_ATTRIBUTE, userId);
        return true;
    }
}
