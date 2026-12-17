package com.thiagoaio.api.user

import com.thiagoaio.api.auth.AdminOnly
import com.thiagoaio.api.user.dto.UserDto
import com.thiagoaio.api.user.dto.UserStatusDto
import jakarta.validation.Valid
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping('/users')
class UserController {

    @Autowired
    private UserService userService

    @AdminOnly
    @PostMapping()
    public createUser(@Valid @RequestBody UserDto body) {
        return userService.createUser(body)
    }

    @AdminOnly
    @PatchMapping("/status")
    public Object setUserStatus(@Valid @RequestBody UserStatusDto body) {
        return userService.setUserActive(body);
    }
}