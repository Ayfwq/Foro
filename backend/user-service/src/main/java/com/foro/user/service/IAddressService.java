package com.foro.user.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.foro.user.domain.dto.AddressDTO;
import com.foro.user.domain.po.Address;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author Ayfwq
 * @since 2023-05-05
 */
public interface IAddressService extends IService<Address> {

    AddressDTO saveAddress(AddressDTO addressDTO);
}
