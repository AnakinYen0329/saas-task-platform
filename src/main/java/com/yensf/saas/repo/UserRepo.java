package com.yensf.saas.repo;
import com.yensf.saas.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface UserRepo extends JpaRepository<AppUser,Long>{ java.util.Optional<AppUser> findByUsername(String u);
 java.util.Optional<AppUser> findByEmail(String e);
 boolean existsByUsername(String u); boolean existsByEmail(String e);
}
