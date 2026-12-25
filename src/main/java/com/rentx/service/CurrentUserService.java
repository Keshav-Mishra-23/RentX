package com.rentx.service;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.rentx.domain.UserAccount;
import com.rentx.repository.UserAccountRepository;

@Service
public class CurrentUserService {
	private final UserAccountRepository users;

	public CurrentUserService(UserAccountRepository users) {
		this.users = users;
	}

	public UserAccount requireCurrentUser() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated()
				|| "anonymousUser".equals(authentication.getPrincipal())) {
			throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Please sign in first.");
		}
		UserAccount account = users.findByEmailIgnoreCase(authentication.getName())
				.orElseThrow(() -> new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED,
						"Your account could not be found."));
		if (!account.isActive()) {
			throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "This account is inactive.");
		}
		return account;
	}
}
