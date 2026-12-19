package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface TaskRepo extends JpaRepository<TaskItem,Long>{ java.util.List<TaskItem> findByWorkspaceIdOrderByStatusAscPositionAscIdAsc(Long w);
 java.util.List<TaskItem> findByWorkspaceIdAndProjectIdOrderByStatusAscPositionAscIdAsc(Long w,Long p);
 java.util.Optional<TaskItem> findByIdAndWorkspaceId(Long id,Long w);
 long countByWorkspaceIdAndStatus(Long w,Enums.TaskStatus s);
 long countByWorkspaceId(Long w);
 void deleteByWorkspaceId(Long w);
}
