package cz.cvut.fel.budgetplannerbackend.dto;


import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import java.util.Set;

public record UserDto(
        Long id,
        String userName,
        String userEmail,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String userPassword,
        LocalDateTime userDateRegistration
) { }
