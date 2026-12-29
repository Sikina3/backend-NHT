package com.ansimue.nht.entities;

import java.util.HashSet;
import java.util.Set;

import com.ansimue.nht.model.Role;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
@Inheritance(strategy = InheritanceType.JOINED)
public class UserEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String nom;

    @Column(name = "google_subject", length = 255, unique = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String googleSubject;

    public String getGoogleSubject() {
        return googleSubject;
    }

    public void setGoogleSubject(String googleSubject) {
        this.googleSubject = googleSubject;
    }
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String photoProfile;

    public String getPhotoProfile() {
        return photoProfile;
    }

    public void setPhotoProfile(String photoProfile) {
        this.photoProfile = photoProfile;
    }

    @Column(name = "num_tel")
    @JsonProperty("num_tel")
    private String numTel;

    private String ville;

    @Column(name = "mot_de_passe")
    @JsonProperty(value = "mot_de_passe", access = JsonProperty.Access.WRITE_ONLY)
    private String motDePasse;

    @Enumerated(EnumType.STRING)
    private Role role; // admin, ecrivain, lecteur

    /**
     * Drapeau administrateur séparé du rôle métier : permet à un écrivain (ou lecteur)
     * d'accéder à l'espace d'administration sans perdre son rôle.
     */
    @Column(name = "is_admin")
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean admin = false;

    public boolean isAdmin() {
        return Boolean.TRUE.equals(admin);
    }

    public void setAdmin(Boolean admin) {
        this.admin = admin;
    }

    @ManyToMany
    @JoinTable(name = "achat", joinColumns = @JoinColumn(name = "lecteur_id"), inverseJoinColumns = @JoinColumn(name = "histoire_id"))
    private Set<StoryEntity> histoires = new HashSet<>();

    @ManyToMany
    @JoinTable(name = "achat_chapitres", joinColumns = @JoinColumn(name = "user_id"), inverseJoinColumns = @JoinColumn(name = "chapter_id"))
    private Set<ChapterEntity> purchasedChapters = new HashSet<>();

    private Integer soldeCoins = 0;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "user_follows", joinColumns = @JoinColumn(name = "follower_id"), inverseJoinColumns = @JoinColumn(name = "followed_id"))
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Set<UserEntity> following = new HashSet<>();

    @ManyToMany(mappedBy = "following", fetch = FetchType.LAZY)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Set<UserEntity> followers = new HashSet<>();

    public UserEntity() {
    }

    public Integer getSoldeCoins() {
        return soldeCoins;
    }

    public void setSoldeCoins(Integer soldeCoins) {
        this.soldeCoins = soldeCoins;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getNumTel() {
        return numTel;
    }

    public void setNumTel(String numTel) {
        this.numTel = numTel;
    }

    public String getVille() {
        return ville;
    }

    public void setVille(String ville) {
        this.ville = ville;
    }

    public String getMotDePasse() {
        return motDePasse;
    }

    public void setMotDePasse(String motDePasse) {
        this.motDePasse = motDePasse;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Set<StoryEntity> getHistoires() {
        return histoires;
    }

    public void setHistoires(Set<StoryEntity> histoires) {
        this.histoires = histoires;
    }

    public Set<ChapterEntity> getPurchasedChapters() {
        return purchasedChapters;
    }

    public void setPurchasedChapters(Set<ChapterEntity> purchasedChapters) {
        this.purchasedChapters = purchasedChapters;
    }

    public Set<UserEntity> getFollowing() {
        return following;
    }

    public void setFollowing(Set<UserEntity> following) {
        this.following = following;
    }

    public Set<UserEntity> getFollowers() {
        return followers;
    }

    public void setFollowers(Set<UserEntity> followers) {
        this.followers = followers;
    }
}
