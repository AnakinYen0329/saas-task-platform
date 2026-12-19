package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="invitation")
public class Invitation{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="workspace_id",nullable=false) private Long workspaceId;
 @Column(name="email",nullable=false,length=200) private String email;
 @Column(name="role",nullable=false,length=20) @Enumerated(EnumType.STRING) private Enums.Role role;
 @Column(name="token_hash",unique=true,nullable=false,length=100) private String tokenHash;
 @Column(name="status",nullable=false,length=20) @Enumerated(EnumType.STRING) private Enums.InviteStatus status;
 @Column(name="expires_at",nullable=false) private Instant expiresAt;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getWorkspaceId(){return workspaceId;} public void setWorkspaceId(Long v){this.workspaceId=v;}
 public String getEmail(){return email;} public void setEmail(String v){this.email=v;}
 public Enums.Role getRole(){return role;} public void setRole(Enums.Role v){this.role=v;}
 public String getTokenHash(){return tokenHash;} public void setTokenHash(String v){this.tokenHash=v;}
 public Enums.InviteStatus getStatus(){return status;} public void setStatus(Enums.InviteStatus v){this.status=v;}
 public Instant getExpiresAt(){return expiresAt;} public void setExpiresAt(Instant v){this.expiresAt=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
