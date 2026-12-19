package com.yensf.saas;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @AutoConfigureMockMvc
class ApiTest {
  @Autowired MockMvc mvc; final ObjectMapper json=new ObjectMapper();
  String register(String u,String email) throws Exception{
    String body=mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
      .content("{\"username\":\""+u+"\",\"email\":\""+email+"\",\"password\":\"password123\",\"displayName\":\""+u+"\"}"))
      .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    return json.readTree(body).get("accessToken").asText();
  }
  JsonNode call(String method,String url,String token,String body,int expect) throws Exception{
    var req=switch(method){case "POST"->post(url);case "PATCH"->patch(url);case "DELETE"->delete(url);default->get(url);};
    req.header("Authorization","Bearer "+token);
    if(body!=null)req.contentType(MediaType.APPLICATION_JSON).content(body);
    String s=mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString();
    return s.isBlank()?json.createObjectNode():json.readTree(s);
  }
  long createWs(String token,String name) throws Exception{
    return call("POST","/api/workspaces",token,"{\"name\":\""+name+"\"}",201).get("id").asLong();
  }
  long createProject(String token,long ws) throws Exception{
    return call("POST","/api/workspaces/"+ws+"/projects",token,"{\"name\":\"P1\"}",201).get("id").asLong();
  }

  @Test void tenantIsolation_nonMemberGets404() throws Exception{
    String a=register("owner1","owner1@test.com"), b=register("outsider1","outsider1@test.com");
    long ws=createWs(a,"Team A"); long pid=createProject(a,ws);
    JsonNode task=call("POST","/api/workspaces/"+ws+"/tasks",a,"{\"projectId\":"+pid+",\"title\":\"Secret\"}",201);
    call("GET","/api/workspaces/"+ws+"/tasks",b,null,404);
    call("GET","/api/workspaces/"+ws+"/tasks/"+task.get("id").asLong(),b,null,404);
    call("GET","/api/workspaces/"+ws+"/members",b,null,404);
    call("GET","/api/workspaces/"+ws+"/stats",b,null,404);
    assertEquals(0,call("GET","/api/workspaces",b,null,200).size());
  }
  @Test void rbac_viewerCannotWrite_memberCan() throws Exception{
    String a=register("owner2","owner2@test.com"), v=register("viewer2","viewer2@test.com"), m=register("member2","member2@test.com");
    long ws=createWs(a,"Team B"); long pid=createProject(a,ws);
    String vt=call("POST","/api/workspaces/"+ws+"/invites",a,"{\"email\":\"viewer2@test.com\",\"role\":\"VIEWER\"}",201).get("token").asText();
    call("POST","/api/invites/accept",v,"{\"token\":\""+vt+"\"}",200);
    String mt=call("POST","/api/workspaces/"+ws+"/invites",a,"{\"email\":\"member2@test.com\",\"role\":\"MEMBER\"}",201).get("token").asText();
    call("POST","/api/invites/accept",m,"{\"token\":\""+mt+"\"}",200);
    call("POST","/api/workspaces/"+ws+"/tasks",v,"{\"projectId\":"+pid+",\"title\":\"Nope\"}",403);
    call("POST","/api/workspaces/"+ws+"/tasks",m,"{\"projectId\":"+pid+",\"title\":\"Yes\"}",201);
    call("POST","/api/workspaces/"+ws+"/invites",m,"{\"email\":\"x@test.com\",\"role\":\"MEMBER\"}",403);
    assertEquals(1,call("GET","/api/workspaces/"+ws+"/tasks",v,null,200).size());
  }
  @Test void invite_wrongEmailRejected_revokedRejected() throws Exception{
    String a=register("owner3","owner3@test.com"), b=register("other3","other3@test.com");
    long ws=createWs(a,"Team C");
    JsonNode inv=call("POST","/api/workspaces/"+ws+"/invites",a,"{\"email\":\"someone@test.com\",\"role\":\"MEMBER\"}",201);
    call("POST","/api/invites/accept",b,"{\"token\":\""+inv.get("token").asText()+"\"}",403);
    call("DELETE","/api/workspaces/"+ws+"/invites/"+inv.get("inviteId").asLong(),a,null,200);
    String c=register("someone3","someone@test.com");
    call("POST","/api/invites/accept",c,"{\"token\":\""+inv.get("token").asText()+"\"}",409);
  }
  @Test void lastOwnerCannotLeaveOrBeDemoted() throws Exception{
    String body=mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
      .content("{\"username\":\"owner4\",\"email\":\"owner4@test.com\",\"password\":\"password123\",\"displayName\":\"O4\"}"))
      .andReturn().getResponse().getContentAsString();
    JsonNode auth=json.readTree(body); String a=auth.get("accessToken").asText(); long uid=auth.get("user").get("id").asLong();
    long ws=createWs(a,"Team D");
    call("DELETE","/api/workspaces/"+ws+"/members/"+uid,a,null,409);
    call("PATCH","/api/workspaces/"+ws+"/members/"+uid,a,"{\"role\":\"MEMBER\"}",409);
  }
  @Test void taskLifecycle_moveCommentStatsActivity() throws Exception{
    String a=register("owner5","owner5@test.com");
    long ws=createWs(a,"Team E"); long pid=createProject(a,ws);
    JsonNode t=call("POST","/api/workspaces/"+ws+"/tasks",a,"{\"projectId\":"+pid+",\"title\":\"Ship it\",\"priority\":\"HIGH\",\"labels\":\"release\"}",201);
    long tid=t.get("id").asLong();
    assertEquals("IN_PROGRESS",call("PATCH","/api/workspaces/"+ws+"/tasks/"+tid,a,"{\"status\":\"IN_PROGRESS\"}",200).get("status").asText());
    call("POST","/api/workspaces/"+ws+"/tasks/"+tid+"/comments",a,"{\"body\":\"進行中\"}",201);
    assertEquals(1,call("GET","/api/workspaces/"+ws+"/tasks/"+tid+"/comments",a,null,200).size());
    JsonNode stats=call("GET","/api/workspaces/"+ws+"/stats",a,null,200);
    assertEquals(1,stats.get("total").asLong()); assertEquals(1,stats.get("IN_PROGRESS").asLong());
    assertTrue(call("GET","/api/workspaces/"+ws+"/activity",a,null,200).size()>=3);
    assertEquals(1,call("GET","/api/workspaces/"+ws+"/tasks?q=release",a,null,200).size());
    assertEquals(0,call("GET","/api/workspaces/"+ws+"/tasks?q=nomatch",a,null,200).size());
  }
  @Test void auth_refreshRotationAndLogout() throws Exception{
    String body=mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
      .content("{\"username\":\"owner6\",\"email\":\"owner6@test.com\",\"password\":\"password123\",\"displayName\":\"O6\"}"))
      .andReturn().getResponse().getContentAsString();
    String rt=json.readTree(body).get("refreshToken").asText();
    JsonNode refreshed=call("POST","/api/auth/refresh",rt,"{\"refreshToken\":\""+rt+"\"}",200);
    call("POST","/api/auth/refresh",rt,"{\"refreshToken\":\""+rt+"\"}",401);
    String rt2=refreshed.get("refreshToken").asText();
    call("POST","/api/auth/logout",rt2,"{\"refreshToken\":\""+rt2+"\"}",200);
    call("POST","/api/auth/refresh",rt2,"{\"refreshToken\":\""+rt2+"\"}",401);
  }
  @Test void crossTenantProjectIdRejected() throws Exception{
    String a=register("owner7","owner7@test.com"), b=register("owner8","owner8@test.com");
    long wsA=createWs(a,"Team F"); long pidA=createProject(a,wsA);
    long wsB=createWs(b,"Team G");
    call("POST","/api/workspaces/"+wsB+"/tasks",b,"{\"projectId\":"+pidA+",\"title\":\"Cross\"}",404);
  }

  @Test void subtasks_rbacAndTenantIsolation() throws Exception{
    String a=register("owner9","owner9@test.com"), v=register("viewer9","viewer9@test.com"),
           out=register("outsider9","outsider9@test.com"), b=register("owner10","owner10@test.com");
    long ws=createWs(a,"Team H"); long pid=createProject(a,ws);
    long tid=call("POST","/api/workspaces/"+ws+"/tasks",a,"{\"projectId\":"+pid+",\"title\":\"Parent\"}",201).get("id").asLong();
    String base="/api/workspaces/"+ws+"/tasks/"+tid+"/subtasks";
    long sid=call("POST",base,a,"{\"title\":\"Step 1\"}",201).get("id").asLong();
    call("POST",base,a,"{\"title\":\"Step 2\"}",201);
    assertTrue(call("PATCH",base+"/"+sid,a,"{\"done\":true}",200).get("done").asBoolean());
    JsonNode listed=call("GET","/api/workspaces/"+ws+"/tasks",a,null,200);
    assertEquals(2,listed.get(0).get("subtaskTotal").asLong());
    assertEquals(1,listed.get(0).get("subtaskDone").asLong());
    // 唯讀：可看、不可寫
    String vt=call("POST","/api/workspaces/"+ws+"/invites",a,"{\"email\":\"viewer9@test.com\",\"role\":\"VIEWER\"}",201).get("token").asText();
    call("POST","/api/invites/accept",v,"{\"token\":\""+vt+"\"}",200);
    assertEquals(2,call("GET",base,v,null,200).size());
    call("POST",base,v,"{\"title\":\"Nope\"}",403);
    call("PATCH",base+"/"+sid,v,"{\"done\":false}",403);
    call("DELETE",base+"/"+sid,v,null,403);
    // 非成員：一律 404，不洩漏存在
    call("GET",base,out,null,404);
    call("POST",base,out,"{\"title\":\"Nope\"}",404);
    // 跨租戶：用自己工作區 id 配別人的 taskId 也是 404
    long wsB=createWs(b,"Team I");
    call("GET","/api/workspaces/"+wsB+"/tasks/"+tid+"/subtasks",b,null,404);
    call("DELETE",base+"/"+sid,a,null,200);
    assertEquals(1,call("GET",base,a,null,200).size());
  }
  @Test void unauthenticated401() throws Exception{
    mvc.perform(get("/api/workspaces")).andExpect(status().isUnauthorized());
  }
}
