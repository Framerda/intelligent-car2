package com.intelligentcar.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;

/**
 * 硬件指令模型类
 * 用于定义发送给ESP32-S3硬件的控制指令格式
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HardwareCommand {

    /**
     * 指令类型
     * 可选值：MOTOR, CONTROL, SPEED, DIRECTION, CAMERA, SENSOR_READ, EMERGENCY_STOP, HEARTBEAT
     */
    private String type;

    /**
     * 动作类型
     * 对于MOTOR/CONTROL类型：FORWARD, BACKWARD, LEFT, RIGHT, STOP
     * 对于SPEED类型：SET_SPEED
     * 对于DIRECTION类型：SET_DIRECTION
     * 对于CAMERA类型：PAN_LEFT, PAN_RIGHT, TILT_UP, TILT_DOWN, CENTER
     */
    private String action;

    /**
     * 指令值 - 通用值字段
     * 对于SPEED类型：速度值 (0-100)
     * 对于DIRECTION类型：角度值 (0-360)
     */
    private Integer value;

    /**
     * 速度值 (兼容字段，与value相同)
     * 用于MOTOR/CONTROL指令的速度设置 (0-255 PWM值或0-100百分比)
     */
    private Integer speed;

    /**
     * 左侧电机速度 (0-255 PWM值)
     */
    private Integer leftSpeed;

    /**
     * 右侧电机速度 (0-255 PWM值)
     */
    private Integer rightSpeed;

    /**
     * 持续时间 (毫秒)
     */
    private Integer duration;

    /**
     * 优先级 (1-10，1为最高优先级)
     */
    @Builder.Default
    private Integer priority = 5;

    /**
     * 是否需要确认回复
     */
    @Builder.Default
    private Boolean requireAck = true;

    /**
     * 指令ID (用于追踪和匹配回复)
     */
    private String commandId;

    /**
     * 时间戳
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss.SSS")
    private LocalDateTime timestamp;

    /**
     * 附加参数 (JSON格式的字符串)
     */
    private String extraParams;

    /**
     * 创建控制指令（通用，兼容旧代码）
     */
    public static HardwareCommand createControlCommand(String action, Integer speed, Integer duration) {
        return HardwareCommand.builder()
                .type("CONTROL")
                .action(action)
                .speed(speed)
                .duration(duration)
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 创建电机控制指令
     */
    public static HardwareCommand createMotorCommand(String action, Integer leftSpeed, Integer rightSpeed) {
        return HardwareCommand.builder()
                .type("MOTOR")
                .action(action)
                .leftSpeed(leftSpeed)
                .rightSpeed(rightSpeed)
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 创建速度控制指令
     */
    public static HardwareCommand createSpeedCommand(Integer speed) {
        return HardwareCommand.builder()
                .type("SPEED")
                .action("SET_SPEED")
                .speed(speed)
                .value(speed)  // 同时设置value字段
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 创建方向控制指令
     */
    public static HardwareCommand createDirectionCommand(Integer angle) {
        return HardwareCommand.builder()
                .type("DIRECTION")
                .action("SET_DIRECTION")
                .value(angle)
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 创建摄像头控制指令
     */
    public static HardwareCommand createCameraCommand(String action) {
        return HardwareCommand.builder()
                .type("CAMERA")
                .action(action)
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 创建紧急停止指令
     */
    public static HardwareCommand createEmergencyStopCommand() {
        return HardwareCommand.builder()
                .type("EMERGENCY_STOP")
                .action("STOP_ALL")
                .priority(1)
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 创建心跳指令
     */
    public static HardwareCommand createHeartbeatCommand() {
        return HardwareCommand.builder()
                .type("HEARTBEAT")
                .action("PING")
                .requireAck(false)
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 创建传感器查询指令
     */
    public static HardwareCommand createSensorQueryCommand() {
        return HardwareCommand.builder()
                .type("SENSOR_QUERY")
                .action("GET_ALL_SENSORS")
                .commandId(generateCommandId())
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 生成唯一指令ID
     */
    private static String generateCommandId() {
        return "CMD_" + System.currentTimeMillis() + "_" + (int)(Math.random() * 1000);
    }

    /**
     * 获取速度值（兼容方法）
     * 优先返回speed字段，如果为null则返回value字段
     */
    public Integer getSpeed() {
        if (speed != null) {
            return speed;
        }
        return value; // 如果value字段也用于存储速度值
    }

    /**
     * 设置速度值（兼容方法）
     * 同时设置speed和value字段
     */
    public void setSpeed(Integer speed) {
        this.speed = speed;
        if (speed != null && "SPEED".equals(type) && "SET_SPEED".equals(action)) {
            this.value = speed; // 对于速度指令，同时设置value
        }
    }

    /**
     * 转换为JSON字符串
     */
    public String toJson() {
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            mapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
            return mapper.writeValueAsString(this);
        } catch (Exception e) {
            // 简化的JSON格式作为后备
            StringBuilder sb = new StringBuilder();
            sb.append("{");
            sb.append("\"type\":\"").append(type != null ? type : "").append("\",");
            sb.append("\"action\":\"").append(action != null ? action : "").append("\",");
            if (speed != null) {
                sb.append("\"speed\":").append(speed).append(",");
            }
            if (value != null) {
                sb.append("\"value\":").append(value).append(",");
            }
            if (leftSpeed != null) {
                sb.append("\"leftSpeed\":").append(leftSpeed).append(",");
            }
            if (rightSpeed != null) {
                sb.append("\"rightSpeed\":").append(rightSpeed).append(",");
            }
            if (duration != null) {
                sb.append("\"duration\":").append(duration).append(",");
            }
            sb.append("\"commandId\":\"").append(commandId != null ? commandId : generateCommandId()).append("\",");
            sb.append("\"timestamp\":\"").append(LocalDateTime.now()).append("\"");
            sb.append("}");
            return sb.toString();
        }
    }
}