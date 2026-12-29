package com.ansimue.nht.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Configuration applicative stockée en base (clé / valeur),
 * utilisée quand une variable n'est pas définie en variable d'environnement.
 */
@Entity
@Table(name = "app_config")
public class AppConfigEntity {

    @Id
    @Column(name = "cle", length = 100)
    private String cle;

    @Column(name = "valeur", length = 1000)
    private String valeur;

    public AppConfigEntity() {
    }

    public AppConfigEntity(String cle, String valeur) {
        this.cle = cle;
        this.valeur = valeur;
    }

    public String getCle() {
        return cle;
    }

    public void setCle(String cle) {
        this.cle = cle;
    }

    public String getValeur() {
        return valeur;
    }

    public void setValeur(String valeur) {
        this.valeur = valeur;
    }
}
