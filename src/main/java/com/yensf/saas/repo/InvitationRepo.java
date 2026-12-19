package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface InvitationRepo extends JpaRepository<Invitation,Long>{ java.util.Optional<Invitation> findByTokenHash(String h);
 java.util.List<Invitation> findByWorkspaceIdOrderByCreatedAtDesc(Long w);
 void deleteByWorkspaceId(Long w);
}
