package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="task_item")
public class TaskItem{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="workspace_id",nullable=false) private Long workspaceId;
 @Column(name="project_id",nullable=false) private Long projectId;
 @Column(name="title",nullable=false,length=200) private String title;
 @Column(name="description",length=4000) private String description;
 @Column(name="status",nullable=false,length=20) @Enumerated(EnumType.STRING) private Enums.TaskStatus status;
 @Column(name="priority",nullable=false,length=20) @Enumerated(EnumType.STRING) private Enums.Priority priority;
 @Column(name="assignee_id") private Long assigneeId;
 @Column(name="reporter_id",nullable=false) private Long reporterId;
 @Column(name="due_date") private LocalDate dueDate;
 @Column(name="labels",length=300) private String labels;
 @Column(name="position",nullable=false) private int position;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 @Column(name="updated_at",nullable=false) private Instant updatedAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public Long getWorkspaceId(){return workspaceId;} public void setWorkspaceId(Long v){this.workspaceId=v;}
 public Long getProjectId(){return projectId;} public void setProjectId(Long v){this.projectId=v;}
 public String getTitle(){return title;} public void setTitle(String v){this.title=v;}
 public String getDescription(){return description;} public void setDescription(String v){this.description=v;}
 public Enums.TaskStatus getStatus(){return status;} public void setStatus(Enums.TaskStatus v){this.status=v;}
 public Enums.Priority getPriority(){return priority;} public void setPriority(Enums.Priority v){this.priority=v;}
 public Long getAssigneeId(){return assigneeId;} public void setAssigneeId(Long v){this.assigneeId=v;}
 public Long getReporterId(){return reporterId;} public void setReporterId(Long v){this.reporterId=v;}
 public LocalDate getDueDate(){return dueDate;} public void setDueDate(LocalDate v){this.dueDate=v;}
 public String getLabels(){return labels;} public void setLabels(String v){this.labels=v;}
 public int getPosition(){return position;} public void setPosition(int v){this.position=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
 public Instant getUpdatedAt(){return updatedAt;} public void setUpdatedAt(Instant v){this.updatedAt=v;}
}
