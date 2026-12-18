package com.warkop.resettool;

import com.warkop.api.entity.Pegawai;
import com.warkop.api.repository.PegawaiRepository;
import com.warkop.api.repository.RefreshTokenRepository;
import com.warkop.api.service.PegawaiService;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

/** Minimal persistence/service context for the opt-in one-off reset utility. */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration(exclude = {
        SecurityAutoConfiguration.class,
        SecurityFilterAutoConfiguration.class,
        ServletWebSecurityAutoConfiguration.class
})
@EntityScan(basePackageClasses = Pegawai.class)
@EnableJpaRepositories(basePackageClasses = {
        PegawaiRepository.class,
        RefreshTokenRepository.class
})
@Import({PegawaiService.class, AdminUjiPasswordResetRunner.class})
public class AdminUjiPasswordResetConfiguration {
}
