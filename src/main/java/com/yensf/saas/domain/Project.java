package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="project")
public class Project{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="workspace_id",nullable=false) private Long workspaceId;
 @Column(name="name",nullable=false,length=120) private String name;
 @Column(name="description",length=1000) private String description;
 @Column(name="archived",nullable=false) private boolean archived;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getWorkspaceId(){return workspaceId;} public void setWorkspaceId(Long v){this.workspaceId=v;}
 public String getName(){return name;} public void setName(String v){this.name=v;}
 public String getDescription(){return description;} public void setDescription(String v){this.description=v;}
 public boolean getArchived(){return archived;} public void setArchived(boolean v){this.archived=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
