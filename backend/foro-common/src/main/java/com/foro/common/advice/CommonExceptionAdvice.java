package com.foro.common.advice;

import com.foro.common.domain.R;
import com.foro.common.exception.BadRequestException;
import com.foro.common.exception.CommonException;
import com.foro.common.exception.DbException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.util.NestedServletException;

import javax.servlet.http.HttpServletRequest;
import java.net.BindException;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class CommonExceptionAdvice {

    @ExceptionHandler(DbException.class)
    public ResponseEntity<R<Void>> handleDbException(DbException e) {
        log.error("mysql数据库操作异常 -> ", e);
        return processResponse(e);
    }

    @ExceptionHandler(CommonException.class)
    public ResponseEntity<R<Void>> handleCommonException(CommonException e) {
        log.error("自定义异常 -> {}, 原因：{}", e.getClass().getName(), e.getMessage());
        return processResponse(e);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<Void>> handleValidException(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getAllErrors().stream()
                .map(ObjectError::getDefaultMessage).collect(Collectors.joining("|"));
        log.error("请求参数校验异常 -> {}", msg);
        return processResponse(new BadRequestException(msg));
    }

    @ExceptionHandler({BindException.class, NestedServletException.class})
    public ResponseEntity<R<Void>> handleBindException(Exception e) {
        log.error("请求参数异常 -> {}", e.getMessage());
        return processResponse(new BadRequestException("请求参数格式错误"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleRuntimeException(Exception e, HttpServletRequest request) {
        log.error("其他异常 uri : {} -> ", request != null ? request.getRequestURI() : "", e);
        return processResponse(new CommonException("服务器内部异常", 500));
    }

    private ResponseEntity<R<Void>> processResponse(CommonException e) {
        return ResponseEntity.status(e.getCode()).body(R.error(e));
    }
}
