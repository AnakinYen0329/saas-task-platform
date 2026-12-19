package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="subtask")
public class Subtask{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="workspace_id",nullable=false) private Long workspaceId;
 @Column(name="task_id",nullable=false) private Long taskId;
 @Column(name="title",nullable=false,length=200) private String title;
 @Column(name="done",nullable=false) private boolean done;
 @Column(name="position",nullable=false) private int position;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getWorkspaceId(){return workspaceId;} public void setWorkspaceId(Long v){this.workspaceId=v;}
 public Long getTaskId(){return taskId;} public void setTaskId(Long v){this.taskId=v;}
 public String getTitle(){return title;} public void setTitle(String v){this.title=v;}
 public boolean getDone(){return done;} public void setDone(boolean v){this.done=v;}
 public int getPosition(){return position;} public void setPosition(int v){this.position=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
