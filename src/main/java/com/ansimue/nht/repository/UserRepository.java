package com.ansimue.nht.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ansimue.nht.entities.UserEntity;
import com.ansimue.nht.model.Role;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByNumTel(String numTel);

    Optional<UserEntity> findByGoogleSubject(String googleSubject);

    List<UserEntity> findByRole(Role role);

    long countByRole(Role role);

    @org.springframework.data.jpa.repository.Query("select count(u) from UserEntity u where u.role = com.ansimue.nht.model.Role.admin or u.admin = true")
    long countAdmins();
}
