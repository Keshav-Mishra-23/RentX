package com.rentx.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rentx.domain.UserAccount;
import com.rentx.domain.UserRole;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
	Optional<UserAccount> findByEmailIgnoreCase(String email);
	boolean existsByEmailIgnoreCase(String email);
	long countByRole(UserRole role);
	java.util.List<UserAccount> findAllByRoleOrderByCreatedAtDesc(UserRole role);
}
