package com.ansimue.nht.repository;

import com.ansimue.nht.entities.ReactionEntity;
import com.ansimue.nht.entities.StoryEntity;
import com.ansimue.nht.entities.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import com.ansimue.nht.model.ReactionType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface ReactionRepository extends JpaRepository<ReactionEntity, Long> {
    List<ReactionEntity> findByHistoire(StoryEntity histoire);

    List<ReactionEntity> findByUtilisateurAndHistoireOrderById(UserEntity utilisateur, StoryEntity histoire);

    boolean existsByUtilisateurIdAndHistoireIdAndType(Long userId, Long storyId, ReactionType type);

    @Query("select count(distinct r.utilisateur.id) from ReactionEntity r where r.histoire.id = :storyId and r.type = :type")
    long countReadersByType(@Param("storyId") Long storyId, @Param("type") ReactionType type);
}
