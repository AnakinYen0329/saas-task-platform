package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="refresh_token")
public class RefreshToken{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="user_id",nullable=false) private Long userId;
 @Column(name="token_hash",unique=true,nullable=false,length=100) private String tokenHash;
 @Column(name="expires_at",nullable=false) private Instant expiresAt;
 @Column(name="revoked",nullable=false) private boolean revoked;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getUserId(){return userId;} public void setUserId(Long v){this.userId=v;}
 public String getTokenHash(){return tokenHash;} public void setTokenHash(String v){this.tokenHash=v;}
 public Instant getExpiresAt(){return expiresAt;} public void setExpiresAt(Instant v){this.expiresAt=v;}
 public boolean getRevoked(){return revoked;} public void setRevoked(boolean v){this.revoked=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
