package com.foro.user.domain.dto;

import lombok.Getter;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Getter
@Setter
public class RegisterFormDTO {
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9_\\u4E00-\\u9FFF]{3,32}")
    private String username;

    @NotBlank
    @Size(min = 8, max = 72)
    private String password;
}
