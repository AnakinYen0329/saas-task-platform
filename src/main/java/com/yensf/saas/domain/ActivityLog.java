package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="activity_log")
public class ActivityLog{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="workspace_id",nullable=false) private Long workspaceId;
 @Column(name="actor_id",nullable=false) private Long actorId;
 @Column(name="action",nullable=false,length=60) private String action;
 @Column(name="detail",nullable=false,length=500) private String detail;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getWorkspaceId(){return workspaceId;} public void setWorkspaceId(Long v){this.workspaceId=v;}
 public Long getActorId(){return actorId;} public void setActorId(Long v){this.actorId=v;}
 public String getAction(){return action;} public void setAction(String v){this.action=v;}
 public String getDetail(){return detail;} public void setDetail(String v){this.detail=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
