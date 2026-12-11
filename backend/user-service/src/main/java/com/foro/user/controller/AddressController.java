package com.foro.user.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.UserContext;
import com.foro.user.domain.dto.AddressDTO;
import com.foro.user.domain.po.Address;
import com.foro.user.mapper.AddressMapper;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/addresses")
@RequiredArgsConstructor
@Api(tags = "收货地址管理接口")
public class AddressController {
    private final AddressMapper addressMapper;

    @ApiOperation("根据id查询地址")
    @GetMapping("{addressId}")
    public AddressDTO findAddressById(@PathVariable("addressId") Long id) {
        Address address = addressMapper.selectById(id);
        if (address == null || !address.getUserId().equals(UserContext.getUser())) {
            throw new BadRequestException("地址不属于当前登录用户");
        }
        return BeanUtils.copyBean(address, AddressDTO.class);
    }

    @ApiOperation("查询当前用户地址列表")
    @GetMapping
    public List<AddressDTO> findMyAddresses() {
        List<Address> list = addressMapper.selectList(
                Wrappers.<Address>lambdaQuery().eq(Address::getUserId, UserContext.getUser()));
        return BeanUtils.copyList(list, AddressDTO.class);
    }
}
