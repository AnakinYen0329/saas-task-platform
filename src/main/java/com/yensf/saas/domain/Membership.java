package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="membership")
public class Membership{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="workspace_id",nullable=false) private Long workspaceId;
 @Column(name="user_id",nullable=false) private Long userId;
 @Column(name="role",nullable=false,length=20) @Enumerated(EnumType.STRING) private Enums.Role role;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getWorkspaceId(){return workspaceId;} public void setWorkspaceId(Long v){this.workspaceId=v;}
 public Long getUserId(){return userId;} public void setUserId(Long v){this.userId=v;}
 public Enums.Role getRole(){return role;} public void setRole(Enums.Role v){this.role=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
