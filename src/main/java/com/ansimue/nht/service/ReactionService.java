package com.ansimue.nht.service;

import com.ansimue.nht.dto.ReactionDTO;
import com.ansimue.nht.entities.ReactionEntity;
import com.ansimue.nht.entities.StoryEntity;
import com.ansimue.nht.entities.UserEntity;
import com.ansimue.nht.repository.ReactionRepository;
import com.ansimue.nht.repository.StoryRepository;
import com.ansimue.nht.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.ansimue.nht.model.ReactionType;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ReactionService {

    @Autowired
    private ReactionRepository reactionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoryRepository storyRepository;

    public record LikeState(boolean liked, long likes) {}

    @Transactional(readOnly = true)
    public LikeState getLike(Long storyId, Long userId) {
        boolean liked = reactionRepository.existsByUtilisateurIdAndHistoireIdAndType(userId, storyId, ReactionType.LIKE);
        return new LikeState(liked, reactionRepository.countReadersByType(storyId, ReactionType.LIKE));
    }

    @Transactional
    public LikeState setLike(Long storyId, Long userId, boolean liked) {
        StoryEntity story = lockStory(storyId);
        UserEntity user = findUser(userId);
        List<ReactionEntity> reactions = reactionRepository.findByUtilisateurAndHistoireOrderById(user, story);

        if (liked) {
            saveReaction(user, story, reactions, ReactionType.LIKE);
        } else {
            List<ReactionEntity> likes = reactions.stream().filter(r -> r.getType() == ReactionType.LIKE).toList();
            reactionRepository.deleteAll(likes);
        }
        return new LikeState(liked, reactionRepository.countReadersByType(storyId, ReactionType.LIKE));
    }

    @Transactional
    public ReactionEntity toggleReaction(ReactionDTO dto) {
        StoryEntity story = lockStory(dto.getStoryId());
        UserEntity user = findUser(dto.getUserId());
        List<ReactionEntity> reactions = reactionRepository.findByUtilisateurAndHistoireOrderById(user, story);

        if (reactions.stream().anyMatch(r -> r.getType() == dto.getType())) {
            reactionRepository.deleteAll(reactions);
            return null;
        }
        return saveReaction(user, story, reactions, dto.getType());
    }

    private ReactionEntity saveReaction(UserEntity user, StoryEntity story, List<ReactionEntity> reactions,
            ReactionType type) {
        ReactionEntity reaction = reactions.isEmpty() ? new ReactionEntity() : reactions.getFirst();
        if (reactions.size() > 1) {
            reactionRepository.deleteAll(reactions.subList(1, reactions.size()));
        }
        reaction.setUtilisateur(user);
        reaction.setHistoire(story);
        reaction.setAuteur(story.getAuteur());
        reaction.setType(type);
        return reactionRepository.save(reaction);
    }

    private StoryEntity lockStory(Long storyId) {
        storyRepository.lockForReaction(storyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Story not found"));
        return storyRepository.findById(storyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Story not found"));
    }

    private UserEntity findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
