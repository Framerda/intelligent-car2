package com.intelligentcar.exception;
import com.intelligentcar.exception.HardwareException; // 需要确认这一行存在
import lombok.Getter;

/**
 * 硬件通信异常类
 * 当与ESP32-S3硬件通信发生错误时抛出此异常
 */
@Getter
public class HardwareException extends RuntimeException {

    /**
     * 硬件类型
     * 例如：ESP32-S3, STM32, TB6612等
     */
    private final String hardwareType;

    /**
     * 错误代码
     * 用于标识具体的错误类型
     */
    private final String errorCode;

    /**
     * 错误详情
     * 可选的详细错误信息
     */
    private final String details;

    /**
     * 是否可恢复
     */
    private final boolean recoverable;

    /**
     * 构造函数
     */
    public HardwareException(String message, String hardwareType, String errorCode) {
        super(message);
        this.hardwareType = hardwareType;
        this.errorCode = errorCode;
        this.details = null;
        this.recoverable = isErrorRecoverable(errorCode);
    }

    /**
     * 构造函数（带详情）
     */
    public HardwareException(String message, String hardwareType, String errorCode, String details) {
        super(message + " - " + details);
        this.hardwareType = hardwareType;
        this.errorCode = errorCode;
        this.details = details;
        this.recoverable = isErrorRecoverable(errorCode);
    }

    /**
     * 构造函数（带原因）
     */
    public HardwareException(String message, String hardwareType, String errorCode, Throwable cause) {
        super(message, cause);
        this.hardwareType = hardwareType;
        this.errorCode = errorCode;
        this.details = cause.getMessage();
        this.recoverable = isErrorRecoverable(errorCode);
    }

    /**
     * 构造函数（完整参数）
     */
    public HardwareException(String message, String hardwareType, String errorCode, String details, Throwable cause) {
        super(message + " - " + details, cause);
        this.hardwareType = hardwareType;
        this.errorCode = errorCode;
        this.details = details;
        this.recoverable = isErrorRecoverable(errorCode);
    }

    /**
     * 判断错误是否可恢复
     */
    private boolean isErrorRecoverable(String errorCode) {
        // 可恢复的错误代码
        String[] recoverableCodes = {
                "CONNECT_FAILED", "CONNECT_TIMEOUT", "SEND_TIMEOUT",
                "RECEIVE_TIMEOUT", "HEARTBEAT_MISSED", "RESOURCE_BUSY"
        };

        // 不可恢复的错误代码
        String[] unrecoverableCodes = {
                "HARDWARE_NOT_FOUND", "INVALID_CONFIG", "PERMISSION_DENIED",
                "HARDWARE_FAULT", "POWER_FAILURE", "CRITICAL_ERROR"
        };

        for (String code : unrecoverableCodes) {
            if (code.equals(errorCode)) {
                return false;
            }
        }

        // 默认认为是可恢复的（鼓励重试）
        return true;
    }

    /**
     * 获取完整的错误信息
     */
    public String getFullErrorMessage() {
        StringBuilder sb = new StringBuilder();
        sb.append("硬件异常 [").append(hardwareType).append("]: ");
        sb.append(getMessage());
        sb.append(" (错误代码: ").append(errorCode).append(")");

        if (details != null && !details.isEmpty()) {
            sb.append(" - 详情: ").append(details);
        }

        sb.append(" [").append(recoverable ? "可恢复" : "不可恢复").append("]");

        return sb.toString();
    }

    /**
     * 转换为JSON格式的错误信息
     */
    public String toJson() {
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            java.util.Map<String, Object> errorMap = new java.util.HashMap<>();
            errorMap.put("type", "HARDWARE_ERROR");
            errorMap.put("message", getMessage());
            errorMap.put("hardwareType", hardwareType);
            errorMap.put("errorCode", errorCode);
            errorMap.put("details", details);
            errorMap.put("recoverable", recoverable);
            errorMap.put("timestamp", java.time.LocalDateTime.now().toString());

            return mapper.writeValueAsString(errorMap);
        } catch (Exception e) {
            return "{\"type\":\"HARDWARE_ERROR\",\"message\":\"" + getMessage() +
                    "\",\"hardwareType\":\"" + hardwareType +
                    "\",\"errorCode\":\"" + errorCode + "\"}";
        }
    }

    /**
     * 创建连接失败异常
     */
    public static HardwareException connectionFailed(String hardwareType, String reason) {
        return new HardwareException(
                "连接硬件失败",
                hardwareType,
                "CONNECT_FAILED",
                reason
        );
    }

    /**
     * 创建连接超时异常
     */
    public static HardwareException connectionTimeout(String hardwareType, int timeoutMs) {
        return new HardwareException(
                "连接硬件超时",
                hardwareType,
                "CONNECT_TIMEOUT",
                "超时时间: " + timeoutMs + "ms"
        );
    }

    /**
     * 创建发送失败异常
     */
    public static HardwareException sendFailed(String hardwareType, String command, Throwable cause) {
        return new HardwareException(
                "发送指令失败",
                hardwareType,
                "SEND_FAILED",
                "指令: " + command,
                cause
        );
    }

    /**
     * 创建发送超时异常
     */
    public static HardwareException sendTimeout(String hardwareType, String commandId, int timeoutMs) {
        return new HardwareException(
                "发送指令超时",
                hardwareType,
                "SEND_TIMEOUT",
                "指令ID: " + commandId + ", 超时时间: " + timeoutMs + "ms"
        );
    }

    /**
     * 创建接收超时异常
     */
    public static HardwareException receiveTimeout(String hardwareType, String expectedData, int timeoutMs) {
        return new HardwareException(
                "接收数据超时",
                hardwareType,
                "RECEIVE_TIMEOUT",
                "等待数据: " + expectedData + ", 超时时间: " + timeoutMs + "ms"
        );
    }

    /**
     * 创建心跳丢失异常
     */
    public static HardwareException heartbeatMissed(String hardwareType, int missedCount) {
        return new HardwareException(
                "心跳信号丢失",
                hardwareType,
                "HEARTBEAT_MISSED",
                "连续丢失次数: " + missedCount
        );
    }

    /**
     * 创建硬件未找到异常
     */
    public static HardwareException hardwareNotFound(String hardwareType, String identifier) {
        return new HardwareException(
                "硬件设备未找到",
                hardwareType,
                "HARDWARE_NOT_FOUND",
                "设备标识: " + identifier
        );
    }

    /**
     * 创建配置无效异常
     */
    public static HardwareException invalidConfig(String hardwareType, String configKey, String configValue) {
        return new HardwareException(
                "硬件配置无效",
                hardwareType,
                "INVALID_CONFIG",
                "配置项: " + configKey + " = " + configValue
        );
    }

    /**
     * 创建硬件故障异常
     */
    public static HardwareException hardwareFault(String hardwareType, String faultDescription) {
        return new HardwareException(
                "硬件设备故障",
                hardwareType,
                "HARDWARE_FAULT",
                faultDescription
        );
    }

    /**
     * 创建资源繁忙异常
     */
    public static HardwareException resourceBusy(String hardwareType, String resourceName) {
        return new HardwareException(
                "硬件资源繁忙",
                hardwareType,
                "RESOURCE_BUSY",
                "资源: " + resourceName
        );
    }

    /**
     * 创建权限被拒绝异常
     */
    public static HardwareException permissionDenied(String hardwareType, String operation) {
        return new HardwareException(
                "硬件访问权限被拒绝",
                hardwareType,
                "PERMISSION_DENIED",
                "操作: " + operation
        );
    }

    /**
     * 创建电源故障异常
     */
    public static HardwareException powerFailure(String hardwareType, double voltage) {
        return new HardwareException(
                "电源电压异常",
                hardwareType,
                "POWER_FAILURE",
                "当前电压: " + voltage + "V"
        );
    }

    /**
     * 创建关键错误异常
     */
    public static HardwareException criticalError(String hardwareType, String errorDescription) {
        return new HardwareException(
                "硬件关键错误",
                hardwareType,
                "CRITICAL_ERROR",
                errorDescription
        );
    }

    /**
     * 检查异常是否应该触发重连
     */
    public boolean shouldReconnect() {
        // 如果是可恢复的连接相关错误，应该重连
        return recoverable && (errorCode.equals("CONNECT_FAILED") ||
                errorCode.equals("CONNECT_TIMEOUT") ||
                errorCode.equals("HEARTBEAT_MISSED"));
    }

    /**
     * 检查异常是否应该触发重启
     */
    public boolean shouldRestart() {
        // 如果是不可恢复的错误，可能需要重启
        return !recoverable && (errorCode.equals("HARDWARE_FAULT") ||
                errorCode.equals("CRITICAL_ERROR") ||
                errorCode.equals("POWER_FAILURE"));
    }
}