package com.yensf.saas.config;
import com.yensf.saas.domain.*;
import com.yensf.saas.repo.*;
import com.yensf.saas.service.Core;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.time.*;
@Configuration
public class DemoSeed {
  @Bean CommandLineRunner seed(@Value("${app.demo-seed-enabled:false}") boolean enabled,
      UserRepo users, Core core, PasswordEncoder encoder){
    return args->{
      if(!enabled||users.existsByUsername("demo")) return;
      var demo=core.register("demo","demo@example.com","demo1234","Demo 使用者").user();
      var alice=core.register("alice","alice@example.com","alice1234","Alice").user();
      Workspace w=core.createWorkspace(demo.getId(),"示範團隊");
      String token=(String)core.invite(w.getId(),demo.getId(),"alice@example.com",Enums.Role.MEMBER).get("token");
      core.acceptInvite(alice.getId(),token);
      Project p=core.createProject(w.getId(),demo.getId(),"產品上線","示範專案");
      var t1=core.createTask(w.getId(),demo.getId(),p.getId(),"設計登入頁","完成登入與註冊畫面",Enums.Priority.HIGH,alice.getId(),LocalDate.now().plusDays(3),"frontend,design");
      var t2=core.createTask(w.getId(),demo.getId(),p.getId(),"撰寫 API 文件","Swagger 補齊範例",Enums.Priority.MEDIUM,demo.getId(),LocalDate.now().plusDays(5),"docs");
      core.createTask(w.getId(),alice.getId(),p.getId(),"規劃下一個版本",null,Enums.Priority.LOW,null,null,"planning");
      core.updateTask(w.getId(),demo.getId(),t1.getId(),java.util.Map.of("status","IN_PROGRESS"));
      core.updateTask(w.getId(),demo.getId(),t2.getId(),java.util.Map.of("status","REVIEW"));
      core.addComment(w.getId(),alice.getId(),t1.getId(),"初版畫面完成了，待確認。");
    };
  }
}
