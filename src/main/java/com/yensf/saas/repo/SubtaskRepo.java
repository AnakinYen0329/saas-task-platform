package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface SubtaskRepo extends JpaRepository<Subtask,Long>{
 java.util.List<Subtask> findByTaskIdAndWorkspaceIdOrderByPositionAscIdAsc(Long t,Long w);
 java.util.Optional<Subtask> findByIdAndTaskIdAndWorkspaceId(Long id,Long t,Long w);
 long countByTaskIdAndWorkspaceId(Long t,Long w);
 long countByTaskIdAndWorkspaceIdAndDone(Long t,Long w,boolean done);
 void deleteByTaskIdAndWorkspaceId(Long t,Long w);
 void deleteByWorkspaceId(Long w);
}
