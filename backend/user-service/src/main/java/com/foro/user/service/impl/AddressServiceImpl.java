package com.foro.user.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.UserContext;
import com.foro.user.domain.dto.AddressDTO;
import com.foro.user.domain.po.Address;
import com.foro.user.mapper.AddressMapper;
import com.foro.user.service.IAddressService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author Ayfwq
 * @since 2023-05-05
 */
@Service
public class AddressServiceImpl extends ServiceImpl<AddressMapper, Address> implements IAddressService {

    @Override
    @Transactional
    public AddressDTO saveAddress(AddressDTO addressDTO) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        long existingCount = lambdaQuery().eq(Address::getUserId, userId).count();
        boolean setAsDefault = Integer.valueOf(1).equals(addressDTO.getIsDefault()) || existingCount == 0;
        if (setAsDefault && existingCount > 0) {
            lambdaUpdate().set(Address::getIsDefault, 0).eq(Address::getUserId, userId).update();
        }
        Address address = BeanUtils.copyBean(addressDTO, Address.class);
        address.setId(null);
        address.setUserId(userId);
        address.setIsDefault(setAsDefault ? 1 : 0);
        save(address);
        return BeanUtils.copyBean(address, AddressDTO.class);
    }
}
