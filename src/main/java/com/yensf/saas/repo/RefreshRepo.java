package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface RefreshRepo extends JpaRepository<RefreshToken,Long>{ java.util.Optional<RefreshToken> findByTokenHash(String h);
}
