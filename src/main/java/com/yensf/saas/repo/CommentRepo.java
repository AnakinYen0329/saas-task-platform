package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface CommentRepo extends JpaRepository<TaskComment,Long>{ java.util.List<TaskComment> findByTaskIdAndWorkspaceIdOrderByCreatedAtAsc(Long t,Long w);
 void deleteByWorkspaceId(Long w);
}
