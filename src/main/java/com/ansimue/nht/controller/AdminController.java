package com.ansimue.nht.controller;

import com.ansimue.nht.dto.AdminCommentDTO;
import com.ansimue.nht.dto.AdminLoginRequest;
import com.ansimue.nht.dto.AdminLoginResponse;
import com.ansimue.nht.dto.AdminStatsDTO;
import com.ansimue.nht.dto.AdminStoryDTO;
import com.ansimue.nht.dto.AdminStoryUpdateDTO;
import com.ansimue.nht.dto.AdminUserDTO;
import com.ansimue.nht.dto.AdminUserUpdateDTO;
import com.ansimue.nht.security.AdminAuthInterceptor;
import com.ansimue.nht.service.AdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API de l'espace d'administration NHT.
 * Toutes les routes (sauf /auth/login) sont protégées par AdminAuthInterceptor.
 */
@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    // ─── Authentification ───────────────────────────────────────────

    @PostMapping("/auth/login")
    public ResponseEntity<AdminLoginResponse> login(@RequestBody AdminLoginRequest request) {
        return ResponseEntity.ok(adminService.login(request));
    }

    @GetMapping("/auth/me")
    public ResponseEntity<AdminUserDTO> me(HttpServletRequest request) {
        return ResponseEntity.ok(adminService.getAdmin(currentAdminId(request)));
    }

    // ─── Statistiques ───────────────────────────────────────────────

    @GetMapping("/stats")
    public ResponseEntity<AdminStatsDTO> stats() {
        return ResponseEntity.ok(adminService.getStats());
    }

    // ─── Utilisateurs ───────────────────────────────────────────────

    @GetMapping("/users")
    public ResponseEntity<List<AdminUserDTO>> getUsers(
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "q", required = false) String query) {
        return ResponseEntity.ok(adminService.getUsers(role, query));
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<AdminUserDTO> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getUser(id));
    }

    @PatchMapping("/users/{id}")
    public ResponseEntity<AdminUserDTO> updateUser(@PathVariable Long id,
                                                   @RequestBody AdminUserUpdateDTO dto) {
        return ResponseEntity.ok(adminService.updateUser(id, dto));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id, HttpServletRequest request) {
        adminService.deleteUser(id, currentAdminId(request));
        return ResponseEntity.noContent().build();
    }

    // ─── Histoires ──────────────────────────────────────────────────

    @GetMapping("/stories")
    public ResponseEntity<List<AdminStoryDTO>> getStories(
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "statut", required = false) String statut,
            @RequestParam(value = "auteurId", required = false) Long auteurId) {
        return ResponseEntity.ok(adminService.getStories(query, statut, auteurId));
    }

    @PatchMapping("/stories/{id}")
    public ResponseEntity<AdminStoryDTO> updateStory(@PathVariable Long id,
                                                     @RequestBody AdminStoryUpdateDTO dto) {
        return ResponseEntity.ok(adminService.updateStory(id, dto));
    }

    @DeleteMapping("/stories/{id}")
    public ResponseEntity<Void> deleteStory(@PathVariable Long id) {
        adminService.deleteStory(id);
        return ResponseEntity.noContent().build();
    }

    // ─── Commentaires ───────────────────────────────────────────────

    @GetMapping("/comments")
    public ResponseEntity<List<AdminCommentDTO>> getComments(
            @RequestParam(value = "storyId", required = false) Long storyId,
            @RequestParam(value = "q", required = false) String query) {
        return ResponseEntity.ok(adminService.getComments(storyId, query));
    }

    @DeleteMapping("/comments/{id}")
    public ResponseEntity<Void> deleteComment(@PathVariable Long id) {
        adminService.deleteComment(id);
        return ResponseEntity.noContent().build();
    }

    private Long currentAdminId(HttpServletRequest request) {
        return (Long) request.getAttribute(AdminAuthInterceptor.ADMIN_ID_ATTRIBUTE);
    }
}
