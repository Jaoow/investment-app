package dev.jaoow.investmentapp.application.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserLoginRequest {

    @NotBlank(message = "Email must not be blank")
    @Email(message = "Invalid email format")
    @Size(max = 254, message = "Email must have at most 254 characters")
    private String email;

    // Only an upper bound: accounts created before the 8-character rule must still be able to log in.
    @NotBlank(message = "Password must not be blank")
    @Size(max = 128, message = "Password must have at most 128 characters")
    private String password;

}
