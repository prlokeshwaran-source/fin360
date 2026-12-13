package com.example.fin.config;

import com.example.fin.model.User;
import com.example.fin.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the initial administrator once; credentials can be overridden by deployment environment. */
@Component
public class AdminBootstrap implements CommandLineRunner {
	private final UserRepository users;
	private final PasswordEncoder passwords;
	private final String email;
	private final String password;

	public AdminBootstrap(UserRepository users, PasswordEncoder passwords,
			@Value("${app.admin.email:admin@fin.fintech}") String email,
			@Value("${app.admin.password:Admin@fin360}") String password) {
		this.users = users;
		this.passwords = passwords;
		this.email = email;
		this.password = password;
	}

	@Override
	public void run(String... args) {
		String normalizedEmail = email.trim().toLowerCase(java.util.Locale.ROOT);
		if (users.existsByEmail(normalizedEmail)) return;
		User admin = new User("Administrator", normalizedEmail, passwords.encode(password));
		admin.setRole(User.Role.ADMIN);
		users.save(admin);
	}
}
