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
            where (:role is null or r.name = :role)
              and (:query is null or lower(u.email) like lower(concat('%', :query, '%'))
                   or lower(u.fullName) like lower(concat('%', :query, '%')))
            """)
    Page<User> search(@Param("role") String role, @Param("query") String query, Pageable pageable);
}
