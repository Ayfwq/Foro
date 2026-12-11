package com.foro.common.utils;

import cn.hutool.core.bean.BeanUtil;

import java.util.Collections;
import java.util.List;

public class BeanUtils extends BeanUtil {

    public static <R, T> T copyBean(R source, Class<T> clazz) {
        return source == null ? null : toBean(source, clazz);
    }

    public static <R, T> List<T> copyList(List<R> list, Class<T> clazz) {
        return CollUtils.isEmpty(list) ? Collections.emptyList() : copyToList(list, clazz);
    }
}
