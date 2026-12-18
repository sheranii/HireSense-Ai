package com.hiresense.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @Query("""
            select distinct u from User u join u.roles r
            where (cast(:role as string) is null or r.name = cast(:role as string))
              and (cast(:query as string) is null or lower(u.email) like lower(concat('%', cast(:query as string), '%'))
                   or lower(u.fullName) like lower(concat('%', cast(:query as string), '%')))
            """)
    Page<User> search(@Param("role") String role, @Param("query") String query, Pageable pageable);
}
