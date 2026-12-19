package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface ActivityRepo extends JpaRepository<ActivityLog,Long>{ java.util.List<ActivityLog> findTop50ByWorkspaceIdOrderByCreatedAtDesc(Long w);
 void deleteByWorkspaceId(Long w);
}
