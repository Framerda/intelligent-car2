package com.intelligentcar.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;

/**
 * 传感器数据模型类
 * 用于定义从ESP32-S3接收的传感器数据格式
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CarSensorData {

    /**
     * 前方距离 (厘米)
     */
    @Builder.Default
    private Double frontDistance = 0.0;

    /**
     * 左侧距离 (厘米)
     */
    @Builder.Default
    private Double leftDistance = 0.0;

    /**
     * 右侧距离 (厘米)
     */
    @Builder.Default
    private Double rightDistance = 0.0;

    /**
     * 后侧距离 (厘米)
     */
    @Builder.Default
    private Double rearDistance = 0.0;

    /**
     * 电池电量 (%)
     */
    @Builder.Default
    private Double batteryLevel = 100.0;

    /**
     * 电池电压 (V)
     */
    @Builder.Default
    private Double batteryVoltage = 12.6;

    /**
     * 当前速度 (cm/s)
     */
    @Builder.Default
    private Double speed = 0.0;

    /**
     * 左侧电机速度 (0-255 PWM值)
     */
    @Builder.Default
    private Integer leftMotorSpeed = 0;

    /**
     * 右侧电机速度 (0-255 PWM值)
     */
    @Builder.Default
    private Integer rightMotorSpeed = 0;

    /**
     * 当前方向 (角度，0-360)
     */
    @Builder.Default
    private Integer direction = 0;

    /**
     * IMU - X轴加速度 (m/s²)
     */
    @Builder.Default
    private Double accelX = 0.0;

    /**
     * IMU - Y轴加速度 (m/s²)
     */
    @Builder.Default
    private Double accelY = 0.0;

    /**
     * IMU - Z轴加速度 (m/s²)
     */
    @Builder.Default
    private Double accelZ = 0.0;

    /**
     * IMU - X轴角速度 (度/秒)
     */
    @Builder.Default
    private Double gyroX = 0.0;

    /**
     * IMU - Y轴角速度 (度/秒)
     */
    @Builder.Default
    private Double gyroY = 0.0;

    /**
     * IMU - Z轴角速度 (度/秒)
     */
    @Builder.Default
    private Double gyroZ = 0.0;

    /**
     * 温度 (°C)
     */
    @Builder.Default
    private Double temperature = 25.0;

    /**
     * 湿度 (%)
     */
    @Builder.Default
    private Double humidity = 50.0;

    /**
     * 气压 (hPa)
     */
    @Builder.Default
    private Double pressure = 1013.25;

    /**
     * CPU使用率 (%)
     */
    @Builder.Default
    private Double cpuUsage = 0.0;

    /**
     * 内存使用率 (%)
     */
    @Builder.Default
    private Double memoryUsage = 0.0;

    /**
     * WiFi信号强度 (dBm)
     */
    @Builder.Default
    private Integer wifiRssi = -50;

    /**
     * 小车状态
     * 可选值：IDLE, MOVING_FORWARD, MOVING_BACKWARD, TURNING_LEFT, TURNING_RIGHT, EMERGENCY_STOP
     */
    @Builder.Default
    private String carStatus = "IDLE";

    /**
     * 是否检测到障碍物
     */
    @Builder.Default
    private Boolean obstacleDetected = false;

    /**
     * 最近的障碍物距离 (厘米)
     */
    @Builder.Default
    private Double nearestObstacleDistance = 999.9;

    /**
     * 最近的障碍物方向 (角度)
     */
    @Builder.Default
    private Integer nearestObstacleDirection = 0;

    /**
     * 时间戳
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss.SSS")
    private LocalDateTime timestamp;

    /**
     * 数据来源 (传感器类型)
     */
    private String source;

    /**
     * 数据质量 (0-100)
     */
    @Builder.Default
    private Integer dataQuality = 100;

    /**
     * 创建默认传感器数据实例
     */
    public static CarSensorData createDefault() {
        return CarSensorData.builder()
                .frontDistance(999.9)
                .leftDistance(999.9)
                .rightDistance(999.9)
                .rearDistance(999.9)
                .batteryLevel(100.0)
                .batteryVoltage(12.6)
                .speed(0.0)
                .leftMotorSpeed(0)
                .rightMotorSpeed(0)
                .direction(0)
                .accelX(0.0)
                .accelY(0.0)
                .accelZ(9.8)
                .gyroX(0.0)
                .gyroY(0.0)
                .gyroZ(0.0)
                .temperature(25.0)
                .humidity(50.0)
                .pressure(1013.25)
                .cpuUsage(0.0)
                .memoryUsage(0.0)
                .wifiRssi(-50)
                .carStatus("IDLE")
                .obstacleDetected(false)
                .nearestObstacleDistance(999.9)
                .nearestObstacleDirection(0)
                .timestamp(LocalDateTime.now())
                .source("DEFAULT")
                .dataQuality(100)
                .build();
    }

    /**
     * 更新传感器数据
     */
    public void updateFromJson(String jsonData) {
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            mapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
            CarSensorData newData = mapper.readValue(jsonData, CarSensorData.class);

            // 更新所有非空字段
            if (newData.getFrontDistance() != null) this.frontDistance = newData.getFrontDistance();
            if (newData.getLeftDistance() != null) this.leftDistance = newData.getLeftDistance();
            if (newData.getRightDistance() != null) this.rightDistance = newData.getRightDistance();
            if (newData.getRearDistance() != null) this.rearDistance = newData.getRearDistance();
            if (newData.getBatteryLevel() != null) this.batteryLevel = newData.getBatteryLevel();
            if (newData.getBatteryVoltage() != null) this.batteryVoltage = newData.getBatteryVoltage();
            if (newData.getSpeed() != null) this.speed = newData.getSpeed();
            if (newData.getLeftMotorSpeed() != null) this.leftMotorSpeed = newData.getLeftMotorSpeed();
            if (newData.getRightMotorSpeed() != null) this.rightMotorSpeed = newData.getRightMotorSpeed();
            if (newData.getDirection() != null) this.direction = newData.getDirection();
            if (newData.getAccelX() != null) this.accelX = newData.getAccelX();
            if (newData.getAccelY() != null) this.accelY = newData.getAccelY();
            if (newData.getAccelZ() != null) this.accelZ = newData.getAccelZ();
            if (newData.getGyroX() != null) this.gyroX = newData.getGyroX();
            if (newData.getGyroY() != null) this.gyroY = newData.getGyroY();
            if (newData.getGyroZ() != null) this.gyroZ = newData.getGyroZ();
            if (newData.getTemperature() != null) this.temperature = newData.getTemperature();
            if (newData.getHumidity() != null) this.humidity = newData.getHumidity();
            if (newData.getPressure() != null) this.pressure = newData.getPressure();
            if (newData.getCpuUsage() != null) this.cpuUsage = newData.getCpuUsage();
            if (newData.getMemoryUsage() != null) this.memoryUsage = newData.getMemoryUsage();
            if (newData.getWifiRssi() != null) this.wifiRssi = newData.getWifiRssi();
            if (newData.getCarStatus() != null) this.carStatus = newData.getCarStatus();
            if (newData.getObstacleDetected() != null) this.obstacleDetected = newData.getObstacleDetected();
            if (newData.getNearestObstacleDistance() != null) this.nearestObstacleDistance = newData.getNearestObstacleDistance();
            if (newData.getNearestObstacleDirection() != null) this.nearestObstacleDirection = newData.getNearestObstacleDirection();
            if (newData.getTimestamp() != null) this.timestamp = newData.getTimestamp();
            if (newData.getSource() != null) this.source = newData.getSource();
            if (newData.getDataQuality() != null) this.dataQuality = newData.getDataQuality();

        } catch (Exception e) {
            System.err.println("解析传感器数据失败: " + e.getMessage());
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
            return "{\"frontDistance\":" + frontDistance +
                    ",\"timestamp\":\"" + LocalDateTime.now() + "\"}";
        }
    }

    /**
     * 检查是否有危险障碍物 (距离小于30cm)
     */
    public boolean hasDangerousObstacle() {
        return (frontDistance < 30.0) || (leftDistance < 30.0) ||
                (rightDistance < 30.0) || (rearDistance < 30.0);
    }

    /**
     * 获取最近障碍物的方向和距离
     */
    public String getObstacleInfo() {
        double minDistance = Math.min(Math.min(frontDistance, leftDistance),
                Math.min(rightDistance, rearDistance));

        if (minDistance == frontDistance) {
            return "前方 " + String.format("%.1f", minDistance) + "cm";
        } else if (minDistance == leftDistance) {
            return "左侧 " + String.format("%.1f", minDistance) + "cm";
        } else if (minDistance == rightDistance) {
            return "右侧 " + String.format("%.1f", minDistance) + "cm";
        } else {
            return "后方 " + String.format("%.1f", minDistance) + "cm";
        }
    }
}