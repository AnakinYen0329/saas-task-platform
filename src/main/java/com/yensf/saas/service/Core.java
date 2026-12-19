package com.yensf.saas.service;
import com.yensf.saas.domain.*;
import com.yensf.saas.repo.*;
import io.jsonwebtoken.Jwts;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;

@Service
public class Core {
  final UserRepo users; final WorkspaceRepo workspaces; final MembershipRepo members;
  final InvitationRepo invites; final ProjectRepo projects; final TaskRepo tasks;
  final CommentRepo comments; final ActivityRepo activity; final RefreshRepo refresh; final SubtaskRepo subtasks;
  final PasswordEncoder encoder; final SecretKey jwtKey; final StringRedisTemplate redis;
  public Core(UserRepo u,WorkspaceRepo w,MembershipRepo m,InvitationRepo i,ProjectRepo p,TaskRepo t,
      CommentRepo c,ActivityRepo a,RefreshRepo r,SubtaskRepo st,PasswordEncoder e,SecretKey k,StringRedisTemplate redis){
    users=u;workspaces=w;members=m;invites=i;projects=p;tasks=t;comments=c;activity=a;refresh=r;subtasks=st;encoder=e;jwtKey=k;this.redis=redis;}

  public static ResponseStatusException err(HttpStatus s,String msg){return new ResponseStatusException(s,msg);}
  static String sha256(String s){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
  static String randomToken(){byte[] b=new byte[32];new SecureRandom().nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}

  // ---- auth ----
  public record AuthResult(String accessToken,String refreshToken,AppUser user){}
  @Transactional public AuthResult register(String username,String email,String password,String displayName){
    if(users.existsByUsername(username)) throw err(HttpStatus.CONFLICT,"帳號已被使用");
    if(users.existsByEmail(email.toLowerCase())) throw err(HttpStatus.CONFLICT,"Email 已被使用");
    AppUser u=new AppUser();u.setUsername(username);u.setEmail(email.toLowerCase());
    u.setPasswordHash(encoder.encode(password));u.setDisplayName(displayName);u.setCreatedAt(Instant.now());
    users.save(u); return issue(u);
  }
  @Transactional public AuthResult login(String username,String password){
    rateLimit("login:"+username.toLowerCase(),20,Duration.ofMinutes(10));
    AppUser u=users.findByUsername(username).or(()->users.findByEmail(username.toLowerCase()))
      .orElseThrow(()->err(HttpStatus.UNAUTHORIZED,"帳號或密碼錯誤"));
    if(!encoder.matches(password,u.getPasswordHash())) throw err(HttpStatus.UNAUTHORIZED,"帳號或密碼錯誤");
    return issue(u);
  }
  AuthResult issue(AppUser u){
    String access=Jwts.builder().subject(String.valueOf(u.getId()))
      .issuedAt(Date.from(Instant.now())).expiration(Date.from(Instant.now().plus(Duration.ofHours(2))))
      .signWith(jwtKey).compact();
    String raw=randomToken();
    RefreshToken rt=new RefreshToken();rt.setUserId(u.getId());rt.setTokenHash(sha256(raw));
    rt.setExpiresAt(Instant.now().plus(Duration.ofDays(7)));rt.setCreatedAt(Instant.now());refresh.save(rt);
    return new AuthResult(access,raw,u);
  }
  @Transactional public AuthResult refresh(String raw){
    RefreshToken rt=refresh.findByTokenHash(sha256(raw)).orElseThrow(()->err(HttpStatus.UNAUTHORIZED,"refresh token 無效"));
    if(rt.getRevoked()||rt.getExpiresAt().isBefore(Instant.now())) throw err(HttpStatus.UNAUTHORIZED,"refresh token 已失效");
    rt.setRevoked(true);refresh.save(rt);
    AppUser u=users.findById(rt.getUserId()).orElseThrow(()->err(HttpStatus.UNAUTHORIZED,"使用者不存在"));
    return issue(u);
  }
  @Transactional public void logout(String raw){
    refresh.findByTokenHash(sha256(raw)).ifPresent(rt->{rt.setRevoked(true);refresh.save(rt);});
  }
  public AppUser me(Long uid){return users.findById(uid).orElseThrow(()->err(HttpStatus.UNAUTHORIZED,"使用者不存在"));}
  void rateLimit(String key,int limit,Duration window){
    try{
      String k="ratelimit:"+key; Long n=redis.opsForValue().increment(k);
      if(n!=null&&n==1) redis.expire(k,window);
      if(n!=null&&n>limit) throw err(HttpStatus.TOO_MANY_REQUESTS,"嘗試太頻繁，請稍後再試");
    }catch(ResponseStatusException e){throw e;}catch(Exception ignored){/* Redis 掛掉降級放行 */}
  }

  // ---- tenant guard: 隔離核心 ----
  public Membership requireMember(Long wsId,Long uid){
    return members.findByWorkspaceIdAndUserId(wsId,uid)
      .orElseThrow(()->err(HttpStatus.NOT_FOUND,"工作區不存在")); // 非成員不洩漏存在
  }
  public Membership requireWrite(Long wsId,Long uid){
    Membership m=requireMember(wsId,uid);
    if(!m.getRole().canWrite()) throw err(HttpStatus.FORBIDDEN,"唯讀成員不能修改");
    return m;
  }
  public Membership requireAdmin(Long wsId,Long uid){
    Membership m=requireMember(wsId,uid);
    if(!m.getRole().canAdmin()) throw err(HttpStatus.FORBIDDEN,"需要管理員權限");
    return m;
  }
  void log(Long wsId,Long actor,String action,String detail){
    ActivityLog a=new ActivityLog();a.setWorkspaceId(wsId);a.setActorId(actor);a.setAction(action);
    a.setDetail(detail.length()>500?detail.substring(0,500):detail);a.setCreatedAt(Instant.now());activity.save(a);
    evictStats(wsId);
  }
  void evictStats(Long wsId){try{redis.delete("stats:"+wsId);}catch(Exception ignored){}}

  // ---- workspace ----
  @Transactional public Workspace createWorkspace(Long uid,String name){
    String base=name.toLowerCase().replaceAll("[^a-z0-9]+","-").replaceAll("^-+|-+$","");
    if(base.isBlank()) base="workspace";
    String slug=base; int i=2;
    while(workspaces.existsBySlug(slug)) slug=base+"-"+(i++);
    Workspace w=new Workspace();w.setName(name);w.setSlug(slug);w.setCreatedAt(Instant.now());workspaces.save(w);
    Membership m=new Membership();m.setWorkspaceId(w.getId());m.setUserId(uid);m.setRole(Enums.Role.OWNER);m.setCreatedAt(Instant.now());members.save(m);
    log(w.getId(),uid,"WORKSPACE_CREATED","建立工作區 "+name);
    return w;
  }
  public List<Map<String,Object>> myWorkspaces(Long uid){
    return members.findByUserId(uid).stream().map(m->{
      Workspace w=workspaces.findById(m.getWorkspaceId()).orElseThrow();
      return Map.<String,Object>of("id",w.getId(),"name",w.getName(),"slug",w.getSlug(),"role",m.getRole().name());
    }).toList();
  }
  @Transactional public Workspace renameWorkspace(Long wsId,Long uid,String name){
    requireAdmin(wsId,uid); Workspace w=workspaces.findById(wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"工作區不存在"));
    w.setName(name);workspaces.save(w);log(wsId,uid,"WORKSPACE_RENAMED","改名為 "+name);return w;
  }
  @Transactional public void deleteWorkspace(Long wsId,Long uid){
    Membership m=requireMember(wsId,uid);
    if(m.getRole()!=Enums.Role.OWNER) throw err(HttpStatus.FORBIDDEN,"只有擁有者能刪除工作區");
    subtasks.deleteByWorkspaceId(wsId);comments.deleteByWorkspaceId(wsId);tasks.deleteByWorkspaceId(wsId);projects.deleteByWorkspaceId(wsId);
    invites.deleteByWorkspaceId(wsId);activity.deleteByWorkspaceId(wsId);members.deleteByWorkspaceId(wsId);
    workspaces.deleteById(wsId);evictStats(wsId);
  }

  // ---- members & invites ----
  public List<Map<String,Object>> listMembers(Long wsId,Long uid){
    requireMember(wsId,uid);
    return members.findByWorkspaceId(wsId).stream().map(m->{
      AppUser u=users.findById(m.getUserId()).orElseThrow();
      return Map.<String,Object>of("userId",u.getId(),"username",u.getUsername(),"displayName",u.getDisplayName(),"email",u.getEmail(),"role",m.getRole().name());
    }).toList();
  }
  @Transactional public Map<String,Object> invite(Long wsId,Long uid,String email,Enums.Role role){
    requireAdmin(wsId,uid);
    if(role==Enums.Role.OWNER) throw err(HttpStatus.BAD_REQUEST,"不能邀請為擁有者");
    String raw=randomToken();
    Invitation inv=new Invitation();inv.setWorkspaceId(wsId);inv.setEmail(email.toLowerCase());inv.setRole(role);
    inv.setTokenHash(sha256(raw));inv.setStatus(Enums.InviteStatus.PENDING);
    inv.setExpiresAt(Instant.now().plus(Duration.ofDays(7)));inv.setCreatedAt(Instant.now());invites.save(inv);
    log(wsId,uid,"MEMBER_INVITED","邀請 "+email+" 為 "+role);
    // 正式環境應寄 email；此處回傳 token 供 demo/複製連結（只出現一次，DB 只存 hash）
    return Map.of("inviteId",inv.getId(),"email",inv.getEmail(),"role",role.name(),"token",raw,"expiresAt",inv.getExpiresAt().toString());
  }
  public List<Map<String,Object>> listInvites(Long wsId,Long uid){
    requireAdmin(wsId,uid);
    return invites.findByWorkspaceIdOrderByCreatedAtDesc(wsId).stream().map(i->
      Map.<String,Object>of("id",i.getId(),"email",i.getEmail(),"role",i.getRole().name(),"status",i.getStatus().name(),"expiresAt",i.getExpiresAt().toString())).toList();
  }
  @Transactional public void revokeInvite(Long wsId,Long uid,Long inviteId){
    requireAdmin(wsId,uid);
    Invitation i=invites.findById(inviteId).filter(x->x.getWorkspaceId().equals(wsId))
      .orElseThrow(()->err(HttpStatus.NOT_FOUND,"邀請不存在"));
    i.setStatus(Enums.InviteStatus.REVOKED);invites.save(i);
  }
  @Transactional public Workspace acceptInvite(Long uid,String rawToken){
    Invitation i=invites.findByTokenHash(sha256(rawToken)).orElseThrow(()->err(HttpStatus.NOT_FOUND,"邀請連結無效"));
    if(i.getStatus()!=Enums.InviteStatus.PENDING) throw err(HttpStatus.CONFLICT,"邀請已失效");
    if(i.getExpiresAt().isBefore(Instant.now())) throw err(HttpStatus.CONFLICT,"邀請已過期");
    AppUser u=me(uid);
    if(!u.getEmail().equalsIgnoreCase(i.getEmail())) throw err(HttpStatus.FORBIDDEN,"邀請 Email 與登入帳號不符");
    if(members.findByWorkspaceIdAndUserId(i.getWorkspaceId(),uid).isEmpty()){
      Membership m=new Membership();m.setWorkspaceId(i.getWorkspaceId());m.setUserId(uid);m.setRole(i.getRole());m.setCreatedAt(Instant.now());members.save(m);
    }
    i.setStatus(Enums.InviteStatus.ACCEPTED);invites.save(i);
    log(i.getWorkspaceId(),uid,"MEMBER_JOINED",u.getDisplayName()+" 加入工作區");
    return workspaces.findById(i.getWorkspaceId()).orElseThrow();
  }
  @Transactional public void changeRole(Long wsId,Long uid,Long targetUserId,Enums.Role role){
    Membership meM=requireAdmin(wsId,uid);
    Membership target=members.findByWorkspaceIdAndUserId(wsId,targetUserId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"成員不存在"));
    if(target.getRole()==Enums.Role.OWNER&&role!=Enums.Role.OWNER&&members.countByWorkspaceIdAndRole(wsId,Enums.Role.OWNER)<=1)
      throw err(HttpStatus.CONFLICT,"工作區至少要保留一位擁有者");
    if(role==Enums.Role.OWNER&&meM.getRole()!=Enums.Role.OWNER) throw err(HttpStatus.FORBIDDEN,"只有擁有者能指派擁有者");
    target.setRole(role);members.save(target);log(wsId,uid,"ROLE_CHANGED","調整成員角色為 "+role);
  }
  @Transactional public void removeMember(Long wsId,Long uid,Long targetUserId){
    if(!uid.equals(targetUserId)) requireAdmin(wsId,uid); else requireMember(wsId,uid);
    Membership target=members.findByWorkspaceIdAndUserId(wsId,targetUserId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"成員不存在"));
    if(target.getRole()==Enums.Role.OWNER&&members.countByWorkspaceIdAndRole(wsId,Enums.Role.OWNER)<=1)
      throw err(HttpStatus.CONFLICT,"最後一位擁有者不能離開，請先轉讓或刪除工作區");
    members.delete(target);log(wsId,uid,"MEMBER_REMOVED","成員離開/被移除");
  }

  // ---- projects ----
  @Transactional public Project createProject(Long wsId,Long uid,String name,String desc){
    requireWrite(wsId,uid);
    Project p=new Project();p.setWorkspaceId(wsId);p.setName(name);p.setDescription(desc);p.setCreatedAt(Instant.now());
    projects.save(p);log(wsId,uid,"PROJECT_CREATED","建立專案 "+name);return p;
  }
  public List<Project> listProjects(Long wsId,Long uid){requireMember(wsId,uid);return projects.findByWorkspaceIdOrderByCreatedAtAsc(wsId);}
  @Transactional public Project updateProject(Long wsId,Long uid,Long pid,String name,String desc,Boolean archived){
    requireWrite(wsId,uid);
    Project p=projects.findByIdAndWorkspaceId(pid,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"專案不存在"));
    if(name!=null)p.setName(name); if(desc!=null)p.setDescription(desc); if(archived!=null)p.setArchived(archived);
    projects.save(p);return p;
  }

  // ---- tasks ----
  @Transactional public TaskItem createTask(Long wsId,Long uid,Long projectId,String title,String desc,
      Enums.Priority priority,Long assigneeId,LocalDate due,String labels){
    requireWrite(wsId,uid);
    projects.findByIdAndWorkspaceId(projectId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"專案不存在"));
    if(assigneeId!=null) members.findByWorkspaceIdAndUserId(wsId,assigneeId)
      .orElseThrow(()->err(HttpStatus.BAD_REQUEST,"指派對象不是工作區成員"));
    TaskItem t=new TaskItem();t.setWorkspaceId(wsId);t.setProjectId(projectId);t.setTitle(title);t.setDescription(desc);
    t.setStatus(Enums.TaskStatus.TODO);t.setPriority(priority==null?Enums.Priority.MEDIUM:priority);
    t.setAssigneeId(assigneeId);t.setReporterId(uid);t.setDueDate(due);t.setLabels(labels);
    t.setPosition((int)tasks.countByWorkspaceIdAndStatus(wsId,Enums.TaskStatus.TODO));
    t.setCreatedAt(Instant.now());t.setUpdatedAt(Instant.now());tasks.save(t);
    log(wsId,uid,"TASK_CREATED","建立任務 "+title);return t;
  }
  public List<TaskItem> listTasks(Long wsId,Long uid,Long projectId,String q){
    requireMember(wsId,uid);
    List<TaskItem> list=projectId==null?tasks.findByWorkspaceIdOrderByStatusAscPositionAscIdAsc(wsId)
      :tasks.findByWorkspaceIdAndProjectIdOrderByStatusAscPositionAscIdAsc(wsId,projectId);
    if(q!=null&&!q.isBlank()){String s=q.toLowerCase();
      list=list.stream().filter(t->t.getTitle().toLowerCase().contains(s)
        ||(t.getLabels()!=null&&t.getLabels().toLowerCase().contains(s))).toList();}
    return list;
  }
  public TaskItem getTask(Long wsId,Long uid,Long taskId){
    requireMember(wsId,uid);
    return tasks.findByIdAndWorkspaceId(taskId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"任務不存在"));
  }
  @Transactional public TaskItem updateTask(Long wsId,Long uid,Long taskId,Map<String,Object> patch){
    requireWrite(wsId,uid);
    TaskItem t=tasks.findByIdAndWorkspaceId(taskId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"任務不存在"));
    if(patch.containsKey("projectId")){
      Long pid=((Number)patch.get("projectId")).longValue();
      projects.findByIdAndWorkspaceId(pid,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"專案不存在"));
      t.setProjectId(pid);
    }
    if(patch.containsKey("title"))t.setTitle(String.valueOf(patch.get("title")));
    if(patch.containsKey("description"))t.setDescription(patch.get("description")==null?null:String.valueOf(patch.get("description")));
    if(patch.containsKey("priority"))t.setPriority(Enums.Priority.valueOf(String.valueOf(patch.get("priority"))));
    if(patch.containsKey("labels"))t.setLabels(patch.get("labels")==null?null:String.valueOf(patch.get("labels")));
    if(patch.containsKey("dueDate"))t.setDueDate(patch.get("dueDate")==null?null:LocalDate.parse(String.valueOf(patch.get("dueDate"))));
    if(patch.containsKey("assigneeId")){
      Object v=patch.get("assigneeId");
      if(v==null)t.setAssigneeId(null);else{Long aid=((Number)v).longValue();
        members.findByWorkspaceIdAndUserId(wsId,aid).orElseThrow(()->err(HttpStatus.BAD_REQUEST,"指派對象不是工作區成員"));
        t.setAssigneeId(aid);}
    }
    if(patch.containsKey("status")){
      Enums.TaskStatus ns=Enums.TaskStatus.valueOf(String.valueOf(patch.get("status")));
      if(ns!=t.getStatus()){t.setStatus(ns);t.setPosition((int)tasks.countByWorkspaceIdAndStatus(wsId,ns));
        log(wsId,uid,"TASK_MOVED","任務「"+t.getTitle()+"」移到 "+ns);}
    }
    if(patch.containsKey("position"))t.setPosition(((Number)patch.get("position")).intValue());
    t.setUpdatedAt(Instant.now());tasks.save(t);evictStats(wsId);return t;
  }
  @Transactional public void deleteTask(Long wsId,Long uid,Long taskId){
    requireWrite(wsId,uid);
    TaskItem t=tasks.findByIdAndWorkspaceId(taskId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"任務不存在"));
    subtasks.deleteByTaskIdAndWorkspaceId(taskId,wsId);
    tasks.delete(t);log(wsId,uid,"TASK_DELETED","刪除任務 "+t.getTitle());
  }
  // ---- subtasks（同樣先驗成員/角色，查詢一律帶 workspace 條件） ----
  public List<Subtask> listSubtasks(Long wsId,Long uid,Long taskId){
    requireMember(wsId,uid);
    tasks.findByIdAndWorkspaceId(taskId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"任務不存在"));
    return subtasks.findByTaskIdAndWorkspaceIdOrderByPositionAscIdAsc(taskId,wsId);
  }
  @Transactional public Subtask createSubtask(Long wsId,Long uid,Long taskId,String title){
    requireWrite(wsId,uid);
    TaskItem t=tasks.findByIdAndWorkspaceId(taskId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"任務不存在"));
    Subtask st=new Subtask();st.setWorkspaceId(wsId);st.setTaskId(taskId);st.setTitle(title);
    st.setDone(false);st.setPosition((int)subtasks.countByTaskIdAndWorkspaceId(taskId,wsId));
    st.setCreatedAt(Instant.now());subtasks.save(st);
    log(wsId,uid,"SUBTASK_CREATED","任務「"+t.getTitle()+"」新增子任務 "+title);return st;
  }
  @Transactional public Subtask updateSubtask(Long wsId,Long uid,Long taskId,Long subId,String title,Boolean done){
    requireWrite(wsId,uid);
    Subtask st=subtasks.findByIdAndTaskIdAndWorkspaceId(subId,taskId,wsId)
      .orElseThrow(()->err(HttpStatus.NOT_FOUND,"子任務不存在"));
    if(title!=null&&!title.isBlank())st.setTitle(title);
    if(done!=null)st.setDone(done);
    subtasks.save(st);return st;
  }
  @Transactional public void deleteSubtask(Long wsId,Long uid,Long taskId,Long subId){
    requireWrite(wsId,uid);
    Subtask st=subtasks.findByIdAndTaskIdAndWorkspaceId(subId,taskId,wsId)
      .orElseThrow(()->err(HttpStatus.NOT_FOUND,"子任務不存在"));
    subtasks.delete(st);log(wsId,uid,"SUBTASK_DELETED","刪除子任務 "+st.getTitle());
  }
  public long[] subtaskCounts(Long wsId,Long taskId){
    return new long[]{subtasks.countByTaskIdAndWorkspaceId(taskId,wsId),
      subtasks.countByTaskIdAndWorkspaceIdAndDone(taskId,wsId,true)};
  }
  @Transactional public TaskComment addComment(Long wsId,Long uid,Long taskId,String body){
    requireWrite(wsId,uid);
    tasks.findByIdAndWorkspaceId(taskId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"任務不存在"));
    TaskComment c=new TaskComment();c.setWorkspaceId(wsId);c.setTaskId(taskId);c.setAuthorId(uid);c.setBody(body);c.setCreatedAt(Instant.now());
    comments.save(c);log(wsId,uid,"TASK_COMMENTED","在任務留言");return c;
  }
  public List<TaskComment> listComments(Long wsId,Long uid,Long taskId){
    requireMember(wsId,uid);
    tasks.findByIdAndWorkspaceId(taskId,wsId).orElseThrow(()->err(HttpStatus.NOT_FOUND,"任務不存在"));
    return comments.findByTaskIdAndWorkspaceIdOrderByCreatedAtAsc(taskId,wsId);
  }
  public List<ActivityLog> listActivity(Long wsId,Long uid){requireMember(wsId,uid);return activity.findTop50ByWorkspaceIdOrderByCreatedAtDesc(wsId);}

  public Map<String,Object> stats(Long wsId,Long uid){
    requireMember(wsId,uid);
    try{
      String cached=redis.opsForValue().get("stats:"+wsId);
      if(cached!=null){
        Map<String,Object> m=new LinkedHashMap<>();
        for(String kv:cached.split(",")){String[] p=kv.split("=");m.put(p[0],Long.valueOf(p[1]));}
        m.put("cached",true);return m;
      }
    }catch(Exception ignored){}
    Map<String,Object> m=new LinkedHashMap<>();
    m.put("total",tasks.countByWorkspaceId(wsId));
    for(Enums.TaskStatus s:Enums.TaskStatus.values()) m.put(s.name(),tasks.countByWorkspaceIdAndStatus(wsId,s));
    m.put("members",(long)members.findByWorkspaceId(wsId).size());
    m.put("projects",(long)projects.findByWorkspaceIdOrderByCreatedAtAsc(wsId).size());
    try{
      StringBuilder sb=new StringBuilder();
      m.forEach((k,v)->{if(sb.length()>0)sb.append(",");sb.append(k).append("=").append(v);});
      redis.opsForValue().set("stats:"+wsId,sb.toString(),Duration.ofSeconds(60));
    }catch(Exception ignored){}
    m.put("cached",false);return m;
  }
  public String displayName(Long uid){return users.findById(uid).map(AppUser::getDisplayName).orElse("已刪除使用者");}
}
