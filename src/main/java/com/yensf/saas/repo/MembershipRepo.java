package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface MembershipRepo extends JpaRepository<Membership,Long>{ java.util.Optional<Membership> findByWorkspaceIdAndUserId(Long w,Long u);
 java.util.List<Membership> findByUserId(Long u);
 java.util.List<Membership> findByWorkspaceId(Long w);
 long countByWorkspaceIdAndRole(Long w,Enums.Role r);
 void deleteByWorkspaceId(Long w);
}
