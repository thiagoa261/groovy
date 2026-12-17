package com.thiagoaio.api.user

import com.thiagoaio.api.utils.Utils
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component

@Component
class UserAdminBootstrap implements ApplicationRunner {

    @Autowired
    private UserRepository userRepository

    @Value('${admin.name}')
    private String adminName

    @Value('${admin.email}')
    private String adminEmail

    @Value('${admin.password}')
    private String adminPassword

    @Override
    void run(ApplicationArguments args) {
        if (userRepository.findByEmail(adminEmail) != null) return

        userRepository.save(new UserModel(
                name: adminName,
                email: adminEmail,
                password: Utils.hashString(adminPassword),
                active: true,
                admin: true,
        ))
    }
}
