package com.warkop.api;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.warkop.resettool.AdminUjiPasswordResetConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.web.SecurityFilterChain;

@SpringBootTest
class SistemInformasiWarkopApiApplicationTests {

	@Autowired
	private ApplicationContext applicationContext;

	@Test
	void contextLoads() {
		assertFalse(applicationContext.getBeansOfType(AdminUjiPasswordResetConfiguration.class).size() > 0,
				"Reset bootstrap must stay outside the API component scan");
		assertTrue(applicationContext.getBeansOfType(SecurityFilterChain.class).containsKey("apiSecurityFilterChain"),
				"The main API must retain its Spring Security filter chain");
	}

}
