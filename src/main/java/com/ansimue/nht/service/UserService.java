package com.ansimue.nht.service;

import com.ansimue.nht.entities.UserEntity;
import com.ansimue.nht.entities.WritterEntity;
import com.ansimue.nht.model.Role;
import com.ansimue.nht.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

import com.ansimue.nht.repository.StoryRepository;
import com.ansimue.nht.repository.HistoryRepository;
import com.ansimue.nht.dto.UserStatsDTO;
import com.ansimue.nht.util.PhoneUtils;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final StoryRepository storyRepository;
    private final HistoryRepository historyRepository;

    @Autowired
    private FileStorageService fileStorageService;

    @Autowired
    private GoogleAccountService googleAccountService;

    public String updateProfilePhoto(Long userId, MultipartFile image, String password, String googleIdToken) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        boolean confirmed = user.getGoogleSubject() != null
                ? user.getGoogleSubject().equals(googleAccountService.verify(googleIdToken).getSubject())
                : password != null && password.equals(user.getMotDePasse());
        if (!confirmed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Confirmation du compte invalide");
        }
        String photo = fileStorageService.storeProfilePhoto(image);
        user.setPhotoProfile(photo);
        userRepository.save(user);
        return photo;
    }

    @PersistenceContext
    private EntityManager entityManager;

    public UserService(UserRepository userRepository,
            StoryRepository storyRepository, HistoryRepository historyRepository) {
        this.userRepository = userRepository;
        this.storyRepository = storyRepository;
        this.historyRepository = historyRepository;
    }

    public List<UserEntity> getAllUsers() {
        return userRepository.findAll();
    }

    public UserEntity createUser(UserEntity user) {
        if (user.getMotDePasse() == null || user.getMotDePasse().length() < 6) {
            throw new IllegalArgumentException("Le mot de passe doit contenir au moins 6 caractères.");
        }

        // Toujours enregistrer le numéro dans sa forme canonique (+261XXXXXXXXX)
        if (user.getNumTel() != null) {
            user.setNumTel(PhoneUtils.canonicalize(user.getNumTel()));
        }

        if (user.getNumTel() == null || !isValidMalagasyPhone(user.getNumTel())) {
            throw new IllegalArgumentException(
                    "Numéro de téléphone invalide. Utilisez 032/33/34/37/38 (10 chiffres) ou le format +261.");
        }

        if (user.getRole() == com.ansimue.nht.model.Role.ecrivain) {
            com.ansimue.nht.entities.WritterEntity writter = new com.ansimue.nht.entities.WritterEntity();
            writter.setNom(user.getNom());
            writter.setNumTel(user.getNumTel());
            writter.setVille(user.getVille());
            writter.setMotDePasse(user.getMotDePasse());
            writter.setRole(user.getRole());
            writter.setSoldeCoins(0);
            return userRepository.save(writter);
        }
        user.setSoldeCoins(0);
        return userRepository.save(user);
    }

    private boolean isValidMalagasyPhone(String phone) {
        String clean = phone.replaceAll("\\s+", "");
        // 03[23478]xxxxxxx (10 chiffres)
        // OU +261(0)3[23478]xxxxxxx (12 ou 13 caractères)
        return clean.matches("^03[23478]\\d{7}$") ||
                clean.matches("^\\+261(0)?3[23478]\\d{7}$");
    }

    public Optional<UserEntity> login(String numTel, String motDePasse) {
        if (numTel == null || numTel.isBlank() || motDePasse == null) return Optional.empty();
        String canonical = PhoneUtils.canonicalize(numTel);
        for (String candidate : PhoneUtils.candidates(numTel)) {
            Optional<UserEntity> found = userRepository.findByNumTel(candidate);
            if (found.isPresent()) {
                UserEntity user = found.get();
                if (!motDePasse.equals(user.getMotDePasse())) {
                    return Optional.empty();
                }
                // Migration douce : convertit les anciens numéros +2610XXXXXXXXX vers le format canonique
                if (canonical.startsWith("+261") && !canonical.equals(user.getNumTel())) {
                    user.setNumTel(canonical);
                    userRepository.save(user);
                }
                return Optional.of(user);
            }
        }
        return Optional.empty();
    }

    public Optional<UserEntity> getUserById(Long id) {
        return userRepository.findById(id);
    }

    /**
     * Upgrades a lecteur to ecrivain safely.
     * Uses native queries to bypass JPA inheritance swap restrictions.
     */
    @Transactional
    public Optional<UserEntity> becomeWriter(Long userId, String biographie) {
        Optional<UserEntity> optUser = userRepository.findById(userId);
        if (optUser.isEmpty())
            return Optional.empty();

        UserEntity user = optUser.get();
        if (user.getRole() == Role.ecrivain)
            return Optional.of(user);

        // 1. Update the role in 'users' table
        entityManager.createNativeQuery("UPDATE users SET role = 'ecrivain' WHERE id = :id")
                .setParameter("id", userId)
                .executeUpdate();

        // 2. Insert into 'ecrivains' table (JOINED inheritance table for extra data)
        // We check if it already exists to be safe
        entityManager.createNativeQuery(
                "INSERT INTO ecrivains (id, biographie) VALUES (:id, :bio) " +
                        "ON DUPLICATE KEY UPDATE biographie = :bio")
                .setParameter("id", userId)
                .setParameter("bio", biographie != null ? biographie : "")
                .executeUpdate();

        // Refresh entity to get updated state
        entityManager.flush();
        entityManager.clear();
        return userRepository.findById(userId);
    }

    @Transactional(readOnly = true)
    public Optional<UserStatsDTO> getUserStats(Long userId) {
        return userRepository.findById(userId).map(user -> {
            boolean writer = user.getRole() == Role.ecrivain || user instanceof WritterEntity;
            int storiesCount = writer ? storyRepository.countByAuteurId(userId) : 0;
            long reads = writer ? storyRepository.countReadsByAuthor(userId)
                    : historyRepository.countByUtilisateur(user);
            return new UserStatsDTO(storiesCount, (int) reads,
                    countFollows("followed_id", userId), countFollows("follower_id", userId));
        });
    }

    private int countFollows(String column, Long userId) {
        return ((Number) entityManager.createNativeQuery("SELECT COUNT(*) FROM user_follows WHERE " + column + " = :id")
                .setParameter("id", userId)
                .getSingleResult()).intValue();
    }

    @Transactional
    public void followUser(Long followerId, Long followedId) {
        if (followerId.equals(followedId))
            return;
        entityManager.createNativeQuery(
                "INSERT INTO user_follows (follower_id, followed_id) VALUES (:followerId, :followedId) ON DUPLICATE KEY UPDATE follower_id = user_follows.follower_id")
                .setParameter("followerId", followerId)
                .setParameter("followedId", followedId)
                .executeUpdate();
    }

    @Transactional
    public void unfollowUser(Long followerId, Long followedId) {
        entityManager.createNativeQuery(
                "DELETE FROM user_follows WHERE follower_id = :followerId AND followed_id = :followedId")
                .setParameter("followerId", followerId)
                .setParameter("followedId", followedId)
                .executeUpdate();
    }

    public boolean isFollowing(Long followerId, Long followedId) {
        Number count = (Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM user_follows WHERE follower_id = :followerId AND followed_id = :followedId")
                .setParameter("followerId", followerId)
                .setParameter("followedId", followedId)
                .getSingleResult();
        return count.intValue() > 0;
    }
}
