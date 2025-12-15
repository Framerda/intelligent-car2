package com.intelligentcar.exception;

// Spring框架导入
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.NoHandlerFoundException;

// Java标准库导入
import java.util.Map;
import java.util.HashMap;
import java.time.LocalDateTime;

// 自定义异常导入
import com.intelligentcar.exception.HardwareException;
/**
 * 全局异常处理器
 * 用于统一处理应用程序中的异常
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理硬件异常
     */
    @ExceptionHandler(HardwareException.class)
    public ResponseEntity<Map<String, Object>> handleHardwareException(HardwareException e) {
        // 使用 createErrorMap 方法（返回 Map）
    Map<String, Object> errorResponse = createErrorMap(
            e.isRecoverable() ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.INTERNAL_SERVER_ERROR,
            "硬件通信错误",
            e.getMessage()
    );

        // 添加硬件异常特有的信息
        errorResponse.put("hardwareType", e.getHardwareType());
        errorResponse.put("errorCode", e.getErrorCode());
        errorResponse.put("details", e.getDetails());
        errorResponse.put("recoverable", e.isRecoverable());
        errorResponse.put("shouldReconnect", e.shouldReconnect());
        errorResponse.put("shouldRestart", e.shouldRestart());

        return new ResponseEntity<>(errorResponse,
                e.isRecoverable() ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.INTERNAL_SERVER_ERROR);
    }

    /**
     * 处理404异常
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ResponseEntity<Map<String, Object>> handleNotFoundException(NoHandlerFoundException e) {
        return new ResponseEntity<>(createErrorMap(HttpStatus.NOT_FOUND, "资源未找到", e.getMessage()),
                HttpStatus.NOT_FOUND);
    }

    /**
     * 处理所有其他异常
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ResponseEntity<Map<String, Object>> handleAllExceptions(Exception e) {
        return new ResponseEntity<>(createErrorMap(HttpStatus.INTERNAL_SERVER_ERROR,
                "服务器内部错误", e.getMessage()),
                HttpStatus.INTERNAL_SERVER_ERROR);
    }

    /**
     * 创建统一的错误响应 Map（返回 Map 而不是 ResponseEntity）
     */
    private Map<String, Object> createErrorMap(
            HttpStatus status, String error, String message) {

        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("timestamp", LocalDateTime.now());
        errorResponse.put("status", status.value());
        errorResponse.put("error", error);
        errorResponse.put("message", message);
        errorResponse.put("path", "智能小车控制平台");

        return errorResponse;
    }

    /**
     * 创建完整的 ResponseEntity 错误响应（如果需要的话）
     * 这个方法与上面的 createErrorMap 类似，但返回的是 ResponseEntity
     */
    private ResponseEntity<Map<String, Object>> createErrorResponse(
            HttpStatus status, String error, String message) {

        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("timestamp", LocalDateTime.now());
        errorResponse.put("status", status.value());
        errorResponse.put("error", error);
        errorResponse.put("message", message);
        errorResponse.put("path", "智能小车控制平台");

        return new ResponseEntity<>(errorResponse, status);
    }
}