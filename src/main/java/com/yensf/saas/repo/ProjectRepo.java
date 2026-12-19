package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface ProjectRepo extends JpaRepository<Project,Long>{ java.util.List<Project> findByWorkspaceIdOrderByCreatedAtAsc(Long w);
 java.util.Optional<Project> findByIdAndWorkspaceId(Long id,Long w);
 void deleteByWorkspaceId(Long w);
}
