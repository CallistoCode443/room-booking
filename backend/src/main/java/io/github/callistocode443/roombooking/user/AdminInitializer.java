package io.github.callistocode443.roombooking.user;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
class AdminInitializer implements ApplicationRunner {
    private final UserService users;
    private final String email;
    private final String password;

    AdminInitializer(UserService users, @Value("${auth.admin-email}") String email,
                     @Value("${auth.admin-password}") String password) {
        this.users = users;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        users.initializeAdmin(email, password);
    }
}
