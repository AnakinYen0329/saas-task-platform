package com.yensf.saas.web;
import com.yensf.saas.domain.*;
import com.yensf.saas.service.Core;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api")
public class Api {
  final Core core; public Api(Core c){core=c;}
  static Long uid(Authentication a){return (Long)a.getPrincipal();}

  public record RegisterReq(@NotBlank @Size(min=3,max=30) String username,@NotBlank @Email String email,
    @NotBlank @Size(min=8,max=100) String password,@NotBlank @Size(max=80) String displayName){}
  public record LoginReq(@NotBlank String username,@NotBlank String password){}
  public record RefreshReq(@NotBlank String refreshToken){}
  Map<String,Object> authBody(Core.AuthResult r){
    return Map.of("accessToken",r.accessToken(),"refreshToken",r.refreshToken(),
      "user",Map.of("id",r.user().getId(),"username",r.user().getUsername(),"email",r.user().getEmail(),"displayName",r.user().getDisplayName()));
  }
  @Tag(name="Auth") @Operation(summary="註冊")
  @PostMapping("/auth/register") ResponseEntity<?> register(@Valid @RequestBody RegisterReq r){
    return ResponseEntity.status(201).body(authBody(core.register(r.username(),r.email(),r.password(),r.displayName())));}
  @Tag(name="Auth") @Operation(summary="登入")
  @PostMapping("/auth/login") Map<String,Object> login(@Valid @RequestBody LoginReq r){return authBody(core.login(r.username(),r.password()));}
  @Tag(name="Auth") @Operation(summary="Refresh token 輪替")
  @PostMapping("/auth/refresh") Map<String,Object> refresh(@Valid @RequestBody RefreshReq r){return authBody(core.refresh(r.refreshToken()));}
  @Tag(name="Auth") @Operation(summary="登出")
  @PostMapping("/auth/logout") Map<String,Object> logout(@Valid @RequestBody RefreshReq r){core.logout(r.refreshToken());return Map.of("ok",true);}
  @GetMapping("/me") Map<String,Object> me(Authentication a){AppUser u=core.me(uid(a));
    return Map.of("id",u.getId(),"username",u.getUsername(),"email",u.getEmail(),"displayName",u.getDisplayName());}

  public record NameReq(@NotBlank @Size(max=100) String name){}
  @Tag(name="Workspace") @Operation(summary="建立工作區（租戶）")
  @PostMapping("/workspaces") ResponseEntity<?> createWs(Authentication a,@Valid @RequestBody NameReq r){
    Workspace w=core.createWorkspace(uid(a),r.name());
    return ResponseEntity.status(201).body(Map.of("id",w.getId(),"name",w.getName(),"slug",w.getSlug(),"role","OWNER"));}
  @GetMapping("/workspaces") List<Map<String,Object>> myWs(Authentication a){return core.myWorkspaces(uid(a));}
  @PatchMapping("/workspaces/{wsId}") Map<String,Object> renameWs(Authentication a,@PathVariable Long wsId,@Valid @RequestBody NameReq r){
    Workspace w=core.renameWorkspace(wsId,uid(a),r.name());return Map.of("id",w.getId(),"name",w.getName(),"slug",w.getSlug());}
  @DeleteMapping("/workspaces/{wsId}") Map<String,Object> deleteWs(Authentication a,@PathVariable Long wsId){
    core.deleteWorkspace(wsId,uid(a));return Map.of("ok",true);}

  public record InviteReq(@NotBlank @Email String email,@NotNull Enums.Role role){}
  @Tag(name="Members") @Operation(summary="邀請成員（回傳一次性 token，正式環境寄 email）")
  @PostMapping("/workspaces/{wsId}/invites") ResponseEntity<?> invite(Authentication a,@PathVariable Long wsId,@Valid @RequestBody InviteReq r){
    return ResponseEntity.status(201).body(core.invite(wsId,uid(a),r.email(),r.role()));}
  @GetMapping("/workspaces/{wsId}/invites") List<Map<String,Object>> invites(Authentication a,@PathVariable Long wsId){return core.listInvites(wsId,uid(a));}
  @DeleteMapping("/workspaces/{wsId}/invites/{id}") Map<String,Object> revoke(Authentication a,@PathVariable Long wsId,@PathVariable Long id){
    core.revokeInvite(wsId,uid(a),id);return Map.of("ok",true);}
  public record AcceptReq(@NotBlank String token){}
  @PostMapping("/invites/accept") Map<String,Object> accept(Authentication a,@Valid @RequestBody AcceptReq r){
    Workspace w=core.acceptInvite(uid(a),r.token());return Map.of("id",w.getId(),"name",w.getName(),"slug",w.getSlug());}
  @GetMapping("/workspaces/{wsId}/members") List<Map<String,Object>> members(Authentication a,@PathVariable Long wsId){return core.listMembers(wsId,uid(a));}
  public record RoleReq(@NotNull Enums.Role role){}
  @PatchMapping("/workspaces/{wsId}/members/{userId}") Map<String,Object> role(Authentication a,@PathVariable Long wsId,@PathVariable Long userId,@Valid @RequestBody RoleReq r){
    core.changeRole(wsId,uid(a),userId,r.role());return Map.of("ok",true);}
  @DeleteMapping("/workspaces/{wsId}/members/{userId}") Map<String,Object> remove(Authentication a,@PathVariable Long wsId,@PathVariable Long userId){
    core.removeMember(wsId,uid(a),userId);return Map.of("ok",true);}

  public record ProjectReq(@NotBlank @Size(max=120) String name,@Size(max=1000) String description){}
  public record ProjectPatch(@Size(max=120) String name,@Size(max=1000) String description,Boolean archived){}
  Map<String,Object> projectBody(Project p){Map<String,Object>m=new LinkedHashMap<>();
    m.put("id",p.getId());m.put("workspaceId",p.getWorkspaceId());m.put("name",p.getName());
    m.put("description",p.getDescription());m.put("archived",p.getArchived());return m;}
  @PostMapping("/workspaces/{wsId}/projects") ResponseEntity<?> createProject(Authentication a,@PathVariable Long wsId,@Valid @RequestBody ProjectReq r){
    return ResponseEntity.status(201).body(projectBody(core.createProject(wsId,uid(a),r.name(),r.description())));}
  @GetMapping("/workspaces/{wsId}/projects") List<Map<String,Object>> projects(Authentication a,@PathVariable Long wsId){
    return core.listProjects(wsId,uid(a)).stream().map(this::projectBody).toList();}
  @PatchMapping("/workspaces/{wsId}/projects/{pid}") Map<String,Object> patchProject(Authentication a,@PathVariable Long wsId,@PathVariable Long pid,@RequestBody ProjectPatch r){
    return projectBody(core.updateProject(wsId,uid(a),pid,r.name(),r.description(),r.archived()));}

  public record TaskReq(@NotNull Long projectId,@NotBlank @Size(max=200) String title,@Size(max=4000) String description,
    Enums.Priority priority,Long assigneeId,LocalDate dueDate,@Size(max=300) String labels){}
  Map<String,Object> taskBody(TaskItem t){Map<String,Object>m=new LinkedHashMap<>();
    m.put("id",t.getId());m.put("workspaceId",t.getWorkspaceId());m.put("projectId",t.getProjectId());
    m.put("title",t.getTitle());m.put("description",t.getDescription());m.put("status",t.getStatus().name());
    m.put("priority",t.getPriority().name());m.put("assigneeId",t.getAssigneeId());
    m.put("assigneeName",t.getAssigneeId()==null?null:core.displayName(t.getAssigneeId()));
    m.put("reporterId",t.getReporterId());m.put("dueDate",t.getDueDate()==null?null:t.getDueDate().toString());
    m.put("labels",t.getLabels());m.put("position",t.getPosition());
    long[] sc=core.subtaskCounts(t.getWorkspaceId(),t.getId());
    m.put("subtaskTotal",sc[0]);m.put("subtaskDone",sc[1]);
    m.put("createdAt",t.getCreatedAt().toString());m.put("updatedAt",t.getUpdatedAt().toString());return m;}
  @Tag(name="Tasks") @Operation(summary="建立任務")
  @PostMapping("/workspaces/{wsId}/tasks") ResponseEntity<?> createTask(Authentication a,@PathVariable Long wsId,@Valid @RequestBody TaskReq r){
    return ResponseEntity.status(201).body(taskBody(core.createTask(wsId,uid(a),r.projectId(),r.title(),r.description(),r.priority(),r.assigneeId(),r.dueDate(),r.labels())));}
  @GetMapping("/workspaces/{wsId}/tasks") List<Map<String,Object>> tasks(Authentication a,@PathVariable Long wsId,
      @RequestParam(required=false) Long projectId,@RequestParam(required=false) String q){
    return core.listTasks(wsId,uid(a),projectId,q).stream().map(this::taskBody).toList();}
  @GetMapping("/workspaces/{wsId}/tasks/{taskId}") Map<String,Object> task(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId){
    return taskBody(core.getTask(wsId,uid(a),taskId));}
  @PatchMapping("/workspaces/{wsId}/tasks/{taskId}") Map<String,Object> patchTask(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId,@RequestBody Map<String,Object> patch){
    return taskBody(core.updateTask(wsId,uid(a),taskId,patch));}
  @DeleteMapping("/workspaces/{wsId}/tasks/{taskId}") Map<String,Object> deleteTask(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId){
    core.deleteTask(wsId,uid(a),taskId);return Map.of("ok",true);}

  public record SubtaskReq(@NotBlank @Size(max=200) String title){}
  public record SubtaskPatch(@Size(max=200) String title,Boolean done){}
  Map<String,Object> subtaskBody(Subtask st){Map<String,Object>m=new LinkedHashMap<>();
    m.put("id",st.getId());m.put("taskId",st.getTaskId());m.put("title",st.getTitle());
    m.put("done",st.getDone());m.put("position",st.getPosition());return m;}
  @Tag(name="Tasks") @Operation(summary="任務子任務清單")
  @GetMapping("/workspaces/{wsId}/tasks/{taskId}/subtasks") List<Map<String,Object>> subtasks(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId){
    return core.listSubtasks(wsId,uid(a),taskId).stream().map(this::subtaskBody).toList();}
  @PostMapping("/workspaces/{wsId}/tasks/{taskId}/subtasks") ResponseEntity<?> createSubtask(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId,@Valid @RequestBody SubtaskReq r){
    return ResponseEntity.status(201).body(subtaskBody(core.createSubtask(wsId,uid(a),taskId,r.title())));}
  @PatchMapping("/workspaces/{wsId}/tasks/{taskId}/subtasks/{subId}") Map<String,Object> patchSubtask(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId,@PathVariable Long subId,@RequestBody SubtaskPatch r){
    return subtaskBody(core.updateSubtask(wsId,uid(a),taskId,subId,r.title(),r.done()));}
  @DeleteMapping("/workspaces/{wsId}/tasks/{taskId}/subtasks/{subId}") Map<String,Object> deleteSubtask(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId,@PathVariable Long subId){
    core.deleteSubtask(wsId,uid(a),taskId,subId);return Map.of("ok",true);}

  public record CommentReq(@NotBlank @Size(max=2000) String body){}
  @PostMapping("/workspaces/{wsId}/tasks/{taskId}/comments") ResponseEntity<?> comment(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId,@Valid @RequestBody CommentReq r){
    TaskComment c=core.addComment(wsId,uid(a),taskId,r.body());
    return ResponseEntity.status(201).body(Map.of("id",c.getId(),"body",c.getBody(),"authorId",c.getAuthorId(),
      "authorName",core.displayName(c.getAuthorId()),"createdAt",c.getCreatedAt().toString()));}
  @GetMapping("/workspaces/{wsId}/tasks/{taskId}/comments") List<Map<String,Object>> comments(Authentication a,@PathVariable Long wsId,@PathVariable Long taskId){
    return core.listComments(wsId,uid(a),taskId).stream().map(c->Map.<String,Object>of("id",c.getId(),"body",c.getBody(),
      "authorId",c.getAuthorId(),"authorName",core.displayName(c.getAuthorId()),"createdAt",c.getCreatedAt().toString())).toList();}

  @GetMapping("/workspaces/{wsId}/activity") List<Map<String,Object>> activity(Authentication a,@PathVariable Long wsId){
    return core.listActivity(wsId,uid(a)).stream().map(x->Map.<String,Object>of("id",x.getId(),"action",x.getAction(),
      "detail",x.getDetail(),"actorName",core.displayName(x.getActorId()),"createdAt",x.getCreatedAt().toString())).toList();}
  @Tag(name="Dashboard") @Operation(summary="工作區統計（Redis 快取 60 秒，掛掉降級查 DB）")
  @GetMapping("/workspaces/{wsId}/stats") Map<String,Object> stats(Authentication a,@PathVariable Long wsId){return core.stats(wsId,uid(a));}

  @RestControllerAdvice
  static class Errors{
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String,Object>> handle(ResponseStatusException e){
      return ResponseEntity.status(e.getStatusCode()).body(Map.of("status",e.getStatusCode().value(),
        "code",e.getStatusCode().toString(),"message",e.getReason()==null?"錯誤":e.getReason()));
    }
    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    ResponseEntity<Map<String,Object>> validation(org.springframework.web.bind.MethodArgumentNotValidException e){
      String msg=e.getBindingResult().getFieldErrors().stream().map(f->f.getField()+": "+f.getDefaultMessage()).findFirst().orElse("參數錯誤");
      return ResponseEntity.badRequest().body(Map.of("status",400,"code","VALIDATION","message",msg));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String,Object>> badArg(IllegalArgumentException e){
      return ResponseEntity.badRequest().body(Map.of("status",400,"code","BAD_REQUEST","message",String.valueOf(e.getMessage())));
    }
  }
}
