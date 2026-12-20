package com.ansimue.nht.service;

import com.ansimue.nht.dto.AdminCommentDTO;
import com.ansimue.nht.dto.AdminLoginRequest;
import com.ansimue.nht.dto.AdminLoginResponse;
import com.ansimue.nht.dto.AdminStatsDTO;
import com.ansimue.nht.dto.AdminStoryDTO;
import com.ansimue.nht.dto.AdminStoryUpdateDTO;
import com.ansimue.nht.dto.AdminUserDTO;
import com.ansimue.nht.dto.AdminUserUpdateDTO;
import com.ansimue.nht.dto.UserStatsDTO;
import com.ansimue.nht.entities.CommentaireEntity;
import com.ansimue.nht.entities.StoryEntity;
import com.ansimue.nht.entities.UserEntity;
import com.ansimue.nht.entities.WritterEntity;
import com.ansimue.nht.model.Category;
import com.ansimue.nht.model.Role;
import com.ansimue.nht.model.StoryStatus;
import com.ansimue.nht.repository.ChapterRepository;
import com.ansimue.nht.repository.CommentaireRepository;
import com.ansimue.nht.repository.StoryRepository;
import com.ansimue.nht.repository.UserRepository;
import com.ansimue.nht.security.AdminTokenService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final StoryRepository storyRepository;
    private final ChapterRepository chapterRepository;
    private final CommentaireRepository commentaireRepository;
    private final UserService userService;
    private final AdminTokenService tokenService;

    @PersistenceContext
    private EntityManager entityManager;

    public AdminService(UserRepository userRepository,
                        StoryRepository storyRepository,
                        ChapterRepository chapterRepository,
                        CommentaireRepository commentaireRepository,
                        UserService userService,
                        AdminTokenService tokenService) {
        this.userRepository = userRepository;
        this.storyRepository = storyRepository;
        this.chapterRepository = chapterRepository;
        this.commentaireRepository = commentaireRepository;
        this.userService = userService;
        this.tokenService = tokenService;
    }

    // ─── Authentification ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public AdminLoginResponse login(AdminLoginRequest request) {
        if (request == null || isBlank(request.numTel()) || isBlank(request.motDePasse())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Numéro de téléphone et mot de passe requis");
        }
        UserEntity user = findUserByPhone(request.numTel().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Numéro ou mot de passe incorrect"));
        if (user.getMotDePasse() == null || !user.getMotDePasse().equals(request.motDePasse())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Numéro ou mot de passe incorrect");
        }
        if (user.getRole() != Role.admin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce compte n'a pas les droits administrateur");
        }
        String token = tokenService.createToken(user.getId());
        return new AdminLoginResponse(token, toUserDTO(user));
    }

    private Optional<UserEntity> findUserByPhone(String raw) {
        String cleaned = raw.replaceAll("\\s+", "");
        List<String> candidates = new ArrayList<>();
        candidates.add(cleaned);
        if (cleaned.startsWith("0")) {
            candidates.add("+261" + cleaned.substring(1));
        } else if (!cleaned.startsWith("+")) {
            candidates.add("+261" + cleaned);
        }
        for (String candidate : candidates) {
            Optional<UserEntity> found = userRepository.findByNumTel(candidate);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public AdminUserDTO getAdmin(Long adminId) {
        UserEntity admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Administrateur introuvable"));
        return toUserDTO(admin);
    }

    // ─── Statistiques ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public AdminStatsDTO getStats() {
        long users = userRepository.count();
        long writers = userRepository.countByRole(Role.ecrivain);
        long readers = userRepository.countByRole(Role.lecteur);
        long admins = userRepository.countByRole(Role.admin);
        long stories = storyRepository.count();
        long chapters = chapterRepository.count();
        long comments = commentaireRepository.count();
        long views = countNative("SELECT COUNT(*) FROM story_views");
        long likes = countNative("SELECT COUNT(*) FROM reactions WHERE type = 'LIKE'");
        return new AdminStatsDTO(users, writers, readers, admins, stories, chapters, comments, views, likes);
    }

    private long countNative(String sql) {
        Number result = (Number) entityManager.createNativeQuery(sql).getSingleResult();
        return result == null ? 0L : result.longValue();
    }

    // ─── Utilisateurs (auteurs / lecteurs) ──────────────────────────

    @Transactional(readOnly = true)
    public List<AdminUserDTO> getUsers(String roleFilter, String query) {
        Role role = parseRole(roleFilter);
        List<UserEntity> users = role != null ? userRepository.findByRole(role) : userRepository.findAll();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return users.stream()
                .filter(u -> q.isEmpty()
                        || contains(u.getNom(), q)
                        || contains(u.getNumTel(), q)
                        || contains(u.getVille(), q))
                .sorted(Comparator.comparing(u -> u.getNom() == null ? "" : u.getNom().toLowerCase(Locale.ROOT)))
                .map(this::toUserDTO)
                .toList();
    }

    private Role parseRole(String roleFilter) {
        if (isBlank(roleFilter) || "all".equalsIgnoreCase(roleFilter)) {
            return null;
        }
        try {
            return Role.valueOf(roleFilter.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rôle invalide : " + roleFilter);
        }
    }

    @Transactional(readOnly = true)
    public AdminUserDTO getUser(Long id) {
        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        return toUserDTO(user);
    }

    @Transactional
    public AdminUserDTO updateUser(Long id, AdminUserUpdateDTO dto) {
        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        if (dto.nom() != null && !dto.nom().isBlank()) {
            user.setNom(dto.nom().trim());
        }
        if (dto.ville() != null) {
            user.setVille(dto.ville().trim());
        }
        if (dto.soldeCoins() != null) {
            if (dto.soldeCoins() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le solde de coins ne peut pas être négatif");
            }
            user.setSoldeCoins(dto.soldeCoins());
        }
        if (dto.biographie() != null && user instanceof WritterEntity writer) {
            writer.setBiographie(dto.biographie().trim());
        }
        userRepository.save(user);
        return toUserDTO(user);
    }

    @Transactional
    public void deleteUser(Long id, Long actingAdminId) {
        if (id.equals(actingAdminId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vous ne pouvez pas supprimer votre propre compte");
        }
        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));

        // 1. Supprimer ses histoires (si écrivain)
        for (StoryEntity story : storyRepository.findByAuteurId(id)) {
            purgeStoryAndDelete(story);
        }
        entityManager.flush();

        // 2. Supprimer toutes ses dépendances
        String[] statements = {
                "DELETE FROM commentaires WHERE user_id = :id",
                "DELETE FROM commentaires WHERE auteur_id = :id",
                "DELETE FROM reactions WHERE utilisateur_id = :id",
                "DELETE FROM avis WHERE utilisateur_id = :id",
                "DELETE FROM story_views WHERE user_id = :id",
                "DELETE FROM historique WHERE user_id = :id",
                "DELETE FROM biblio WHERE user_id = :id",
                "DELETE FROM achat WHERE lecteur_id = :id",
                "DELETE FROM achat_chapitres WHERE user_id = :id",
                "DELETE FROM user_follows WHERE follower_id = :id OR followed_id = :id",
                "DELETE FROM recharges_attente WHERE user_id = :id",
                "DELETE FROM transactions WHERE user_id = :id",
        };
        for (String sql : statements) {
            entityManager.createNativeQuery(sql).setParameter("id", id).executeUpdate();
        }

        // 3. Supprimer l'utilisateur (gère la table fille ecrivains via l'héritage JPA)
        userRepository.deleteById(id);
    }

    private AdminUserDTO toUserDTO(UserEntity user) {
        UserStatsDTO stats = userService.getUserStats(user.getId()).orElse(new UserStatsDTO(0, 0, 0, 0));
        String biographie = user instanceof WritterEntity writer ? writer.getBiographie() : null;
        return new AdminUserDTO(
                user.getId(),
                user.getNom(),
                user.getNumTel(),
                user.getVille(),
                user.getRole() != null ? user.getRole().name() : null,
                user.getSoldeCoins(),
                user.getPhotoProfile(),
                biographie,
                user.getGoogleSubject() != null,
                stats.getStoriesCount(),
                stats.getTotalReads(),
                stats.getFollowers(),
                stats.getFollowing());
    }

    // ─── Histoires ──────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AdminStoryDTO> getStories(String query, String statutFilter, Long auteurId) {
        List<StoryEntity> stories = auteurId != null
                ? storyRepository.findByAuteurId(auteurId)
                : storyRepository.findAll();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String statut = isBlank(statutFilter) ? null : statutFilter.trim().toLowerCase(Locale.ROOT);
        return stories.stream()
                .filter(s -> statut == null || s.getStatut().name().equalsIgnoreCase(statut))
                .filter(s -> q.isEmpty()
                        || contains(s.getTitre(), q)
                        || (s.getAuteur() != null && contains(s.getAuteur().getNom(), q)))
                .sorted(Comparator.comparing((StoryEntity s) -> s.getId() == null ? 0L : s.getId()).reversed())
                .map(this::toStoryDTO)
                .toList();
    }

    @Transactional
    public AdminStoryDTO updateStory(Long id, AdminStoryUpdateDTO dto) {
        StoryEntity story = storyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Histoire introuvable"));
        if (dto.titre() != null && !dto.titre().isBlank()) {
            story.setTitre(dto.titre().trim());
        }
        if (dto.description() != null) {
            story.setDescription(dto.description());
        }
        if (dto.categories() != null && !dto.categories().isBlank()) {
            try {
                story.setCategories(Category.valueOf(dto.categories().trim().toLowerCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Catégorie invalide : " + dto.categories());
            }
        }
        if (dto.statut() != null && !dto.statut().isBlank()) {
            try {
                story.setStatut(StoryStatus.valueOf(dto.statut().trim().toLowerCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Statut invalide : " + dto.statut());
            }
        }
        if (dto.prixCoins() != null) {
            if (dto.prixCoins() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le prix ne peut pas être négatif");
            }
            story.setPrixCoins(dto.prixCoins());
        }
        storyRepository.save(story);
        return toStoryDTO(story);
    }

    @Transactional
    public void deleteStory(Long id) {
        StoryEntity story = storyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Histoire introuvable"));
        purgeStoryAndDelete(story);
    }

    private void purgeStoryAndDelete(StoryEntity story) {
        Long id = story.getId();
        String[] statements = {
                "DELETE FROM achat_chapitres WHERE chapter_id IN (SELECT id FROM chapitres WHERE histoire_id = :id)",
                "DELETE FROM commentaires WHERE histoire_id = :id",
                "DELETE FROM reactions WHERE histoire_id = :id",
                "DELETE FROM avis WHERE histoire_id = :id",
                "DELETE FROM story_views WHERE story_id = :id",
                "DELETE FROM historique WHERE histoire_id = :id",
                "DELETE FROM biblio WHERE histoire_id = :id",
                "DELETE FROM achat WHERE histoire_id = :id",
        };
        for (String sql : statements) {
            entityManager.createNativeQuery(sql).setParameter("id", id).executeUpdate();
        }
        // Les chapitres sont supprimés en cascade (CascadeType.ALL + orphanRemoval)
        storyRepository.delete(story);
    }

    private AdminStoryDTO toStoryDTO(StoryEntity story) {
        int chapters = (int) chapterRepository.countByHistoireId(story.getId());
        int comments = (int) commentaireRepository.countByHistoireId(story.getId());
        return new AdminStoryDTO(
                story.getId(),
                story.getTitre(),
                story.getDescription(),
                story.getPhotoCouverture(),
                story.getCategories() != null ? story.getCategories().name() : null,
                story.getStatut().name(),
                story.getPrixCoins(),
                story.getVues() != null ? story.getVues() : 0,
                story.getLikes() != null ? story.getLikes() : 0,
                story.getAuteur() != null ? story.getAuteur().getId() : null,
                story.getAuteur() != null ? story.getAuteur().getNom() : null,
                chapters,
                comments);
    }

    // ─── Commentaires ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AdminCommentDTO> getComments(Long storyId, String query) {
        List<CommentaireEntity> comments = storyId != null
                ? commentaireRepository.findByHistoireIdOrderByDateCommentaireDesc(storyId)
                : commentaireRepository.findAllByOrderByDateCommentaireDesc();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return comments.stream()
                .filter(c -> q.isEmpty()
                        || contains(c.getContenu(), q)
                        || (c.getUtilisateur() != null && contains(c.getUtilisateur().getNom(), q))
                        || (c.getHistoire() != null && contains(c.getHistoire().getTitre(), q)))
                .map(this::toCommentDTO)
                .toList();
    }

    @Transactional
    public void deleteComment(Long id) {
        if (!commentaireRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Commentaire introuvable");
        }
        commentaireRepository.deleteById(id);
    }

    private AdminCommentDTO toCommentDTO(CommentaireEntity c) {
        return new AdminCommentDTO(
                c.getId(),
                c.getContenu(),
                c.getDateCommentaire(),
                c.getUtilisateur() != null ? c.getUtilisateur().getId() : null,
                c.getUtilisateur() != null ? c.getUtilisateur().getNom() : null,
                c.getUtilisateur() != null ? c.getUtilisateur().getPhotoProfile() : null,
                c.getHistoire() != null ? c.getHistoire().getId() : null,
                c.getHistoire() != null ? c.getHistoire().getTitre() : null,
                c.getAuteur() != null ? c.getAuteur().getId() : null,
                c.getAuteur() != null ? c.getAuteur().getNom() : null);
    }

    // ─── Utilitaires ────────────────────────────────────────────────

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean contains(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }
}
