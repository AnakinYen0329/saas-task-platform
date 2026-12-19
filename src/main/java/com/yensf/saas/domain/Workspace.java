package com.yensf.saas.domain;
import jakarta.persistence.*;import java.time.*;
@Entity @Table(name="workspace")
public class Workspace{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="name",nullable=false,length=100) private String name;
 @Column(name="slug",unique=true,nullable=false,length=60) private String slug;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public String getName(){return name;} public void setName(String v){this.name=v;}
 public String getSlug(){return slug;} public void setSlug(String v){this.slug=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){this.createdAt=v;}
}
