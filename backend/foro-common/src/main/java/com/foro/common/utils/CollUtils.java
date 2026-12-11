package com.foro.common.utils;

import cn.hutool.core.collection.CollectionUtil;

import java.util.Collections;
import java.util.List;

public class CollUtils extends CollectionUtil {

    public static <T> List<T> emptyList() {
        return Collections.emptyList();
    }
}
