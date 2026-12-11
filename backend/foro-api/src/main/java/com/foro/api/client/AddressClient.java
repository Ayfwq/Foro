package com.foro.api.client;

import com.foro.api.dto.AddressDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "user-service", contextId = "addressClient")
public interface AddressClient {
    @GetMapping("/addresses/{addressId}")
    AddressDTO findAddressById(@PathVariable("addressId") Long addressId);
}
