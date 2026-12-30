package dev.jaoow.investmentapp.application.dto.response;

import dev.jaoow.investmentapp.domain.entity.user.EmailVerification;
import lombok.Data;

import java.util.Date;
import java.util.Set;

@Data
public class UserResponse {

    private Long id;
    private String name;
    private String email;
    private EmailVerification emailVerification;
    private Date createdAt;
    private Date updatedAt;
    private Set<String> roles;

}
