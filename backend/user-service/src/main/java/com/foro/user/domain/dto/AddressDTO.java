package com.foro.user.domain.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Data
@ApiModel(description = "收货地址实体")
public class AddressDTO {
    @ApiModelProperty("id")
    private Long id;
    @ApiModelProperty("省")
    @NotBlank(message = "省份不能为空")
    @Size(max = 10, message = "省份长度不能超过10个字符")
    private String province;
    @ApiModelProperty("市")
    @NotBlank(message = "城市不能为空")
    @Size(max = 10, message = "城市长度不能超过10个字符")
    private String city;
    @ApiModelProperty("县/区")
    @NotBlank(message = "区县不能为空")
    @Size(max = 10, message = "区县长度不能超过10个字符")
    private String town;
    @ApiModelProperty("手机")
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1\\d{10}$", message = "请输入11位有效手机号")
    private String mobile;
    @ApiModelProperty("详细地址")
    @NotBlank(message = "详细地址不能为空")
    @Size(max = 255, message = "详细地址过长")
    private String street;
    @ApiModelProperty("联系人")
    @NotBlank(message = "收件人不能为空")
    @Size(max = 32, message = "收件人姓名过长")
    private String contact;
    @ApiModelProperty("是否是默认 1默认 0否")
    private Integer isDefault;
    @ApiModelProperty("备注")
    private String notes;
}
