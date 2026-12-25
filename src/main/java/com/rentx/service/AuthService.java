package com.rentx.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentx.domain.UserAccount;
import com.rentx.domain.UserRole;
import com.rentx.dto.RegisterRequest;
import com.rentx.repository.UserAccountRepository;

@Service
public class AuthService {
	private final UserAccountRepository users;
	private final PasswordEncoder passwordEncoder;

	public AuthService(UserAccountRepository users, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public UserAccount register(RegisterRequest request) {
		String email = request.email().trim().toLowerCase();
		if (users.existsByEmailIgnoreCase(email)) {
			throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists.");
		}
		UserAccount account = new UserAccount(request.fullName().trim(), email,
				passwordEncoder.encode(request.password()), request.phone(), UserRole.CUSTOMER);
		return users.save(account);
	}
}
