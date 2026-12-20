package com.ansimue.nht.repository;

import com.ansimue.nht.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import com.ansimue.nht.entities.StoryEntity;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

@Repository
public interface StoryRepository extends JpaRepository<StoryEntity, Long> {
    List<StoryEntity> findByTitreContainingIgnoreCase(String titre);

    List<StoryEntity> findByCategories(Category category);

    @Modifying
    @Query(value = """
            INSERT INTO story_views (story_id, user_id)
            SELECT c.histoire_id, u.id FROM chapitres c CROSS JOIN users u
            WHERE c.id = :chapterId AND c.histoire_id = :storyId AND u.id = :userId
            ON DUPLICATE KEY UPDATE view_id = story_views.view_id
            """, nativeQuery = true)
    void recordView(@Param("storyId") Long storyId, @Param("chapterId") Long chapterId,
            @Param("userId") Long userId);

    @Query(value = "select id from histoires where id = :id for update", nativeQuery = true)
    Optional<Long> lockForReaction(@Param("id") Long id);

    int countByAuteurId(Long authorId);

    List<StoryEntity> findByAuteurId(Long auteurId);

    @Query(value = """
            SELECT COUNT(*) FROM story_views sv
            JOIN histoires s ON s.id = sv.story_id
            WHERE s.ecrivain_id = :authorId
            """, nativeQuery = true)
    long countReadsByAuthor(@Param("authorId") Long authorId);

    int countByAuteur(com.ansimue.nht.entities.WritterEntity auteur);
}
