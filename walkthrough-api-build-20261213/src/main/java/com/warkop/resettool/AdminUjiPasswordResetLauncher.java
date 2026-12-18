package com.warkop.resettool;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;

/** Starts only the minimal non-web context for the opt-in admin test reset. */
public final class AdminUjiPasswordResetLauncher {

    private AdminUjiPasswordResetLauncher() {
    }

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(AdminUjiPasswordResetConfiguration.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }
}
