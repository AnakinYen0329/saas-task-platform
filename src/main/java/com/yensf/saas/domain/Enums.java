package com.yensf.saas.domain;
public class Enums{
 public enum Role{OWNER,ADMIN,MEMBER,VIEWER;
  public boolean canWrite(){return this!=VIEWER;}
  public boolean canAdmin(){return this==OWNER||this==ADMIN;}}
 public enum TaskStatus{TODO,IN_PROGRESS,REVIEW,DONE}
 public enum Priority{LOW,MEDIUM,HIGH,URGENT}
 public enum InviteStatus{PENDING,ACCEPTED,REVOKED}
}
