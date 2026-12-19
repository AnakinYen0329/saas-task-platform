package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="app_user")
public class AppUser{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="username",unique=true,nullable=false,length=30) private String username;
 @Column(name="email",unique=true,nullable=false,length=200) private String email;
 @Column(name="password_hash",nullable=false,length=200) private String passwordHash;
 @Column(name="display_name",nullable=false,length=80) private String displayName;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public String getUsername(){return username;} public void setUsername(String v){this.username=v;}
 public String getEmail(){return email;} public void setEmail(String v){this.email=v;}
 public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String v){this.passwordHash=v;}
 public String getDisplayName(){return displayName;} public void setDisplayName(String v){this.displayName=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
