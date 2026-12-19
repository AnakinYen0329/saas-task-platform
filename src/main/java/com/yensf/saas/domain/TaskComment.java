package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="task_comment")
public class TaskComment{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="workspace_id",nullable=false) private Long workspaceId;
 @Column(name="task_id",nullable=false) private Long taskId;
 @Column(name="author_id",nullable=false) private Long authorId;
 @Column(name="body",nullable=false,length=2000) private String body;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getWorkspaceId(){return workspaceId;} public void setWorkspaceId(Long v){this.workspaceId=v;}
 public Long getTaskId(){return taskId;} public void setTaskId(Long v){this.taskId=v;}
 public Long getAuthorId(){return authorId;} public void setAuthorId(Long v){this.authorId=v;}
 public String getBody(){return body;} public void setBody(String v){this.body=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
