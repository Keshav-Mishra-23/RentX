package com.rentx.controller;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rentx.dto.ApiDtos.UserView;
import com.rentx.dto.LoginRequest;
import com.rentx.dto.RegisterRequest;
import com.rentx.service.ApiException;
import com.rentx.service.AuthService;
import com.rentx.service.CurrentUserService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
	private final AuthService authService;
	private final CurrentUserService currentUser;
	private final AuthenticationManager authenticationManager;
	private final SecurityContextRepository contextRepository;

	public AuthController(AuthService authService, CurrentUserService currentUser,
			AuthenticationManager authenticationManager, SecurityContextRepository contextRepository) {
		this.authService = authService;
		this.currentUser = currentUser;
		this.authenticationManager = authenticationManager;
		this.contextRepository = contextRepository;
	}

	@GetMapping("/csrf")
	public Map<String, String> csrf(CsrfToken token) {
		return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
	}

	@PostMapping("/register")
	public UserView register(@Valid @RequestBody RegisterRequest request) {
		return UserView.from(authService.register(request));
	}

	@PostMapping("/login")
	public UserView login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest,
			HttpServletResponse servletResponse) {
		Authentication authentication;
		try {
			authentication = authenticationManager.authenticate(
					UsernamePasswordAuthenticationToken.unauthenticated(
							request.email().trim().toLowerCase(), request.password()));
		} catch (AuthenticationException exception) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect.");
		}
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		contextRepository.saveContext(context, servletRequest, servletResponse);
		return UserView.from(currentUser.requireCurrentUser());
	}

	@PostMapping("/logout")
	public Map<String, String> logout(HttpServletRequest request) {
		SecurityContextHolder.clearContext();
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		return Map.of("message", "Signed out.");
	}

	@GetMapping("/me")
	public UserView me() {
		return UserView.from(currentUser.requireCurrentUser());
	}
}
