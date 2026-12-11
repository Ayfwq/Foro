package com.foro.api.dto;

import lombok.Data;

@Data
public class AddressDTO {
    private Long id;
    private String province;
    private String city;
    private String town;
    private String mobile;
    private String street;
    private String contact;
}
