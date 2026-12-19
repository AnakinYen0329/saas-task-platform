package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface WorkspaceRepo extends JpaRepository<Workspace,Long>{ boolean existsBySlug(String s);
}
