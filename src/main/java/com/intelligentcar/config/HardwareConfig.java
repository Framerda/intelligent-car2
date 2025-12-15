package com.intelligentcar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 硬件配置类
 * 从application.yml读取硬件连接配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "car.hardware")
public class HardwareConfig {

    // ================ 连接配置 ================

    /**
     * 是否启用硬件连接
     */
    private boolean enabled = false;

    /**
     * 是否启用模拟模式（不连接真实硬件）
     */
    private boolean simulated = true;

    /**
     * 是否自动连接
     */
    private boolean autoConnect = false;

    /**
     * 是否自动重连
     */
    private boolean autoReconnect = false;

    /**
     * ESP32-S3的IP地址或主机名
     */
    private String host = "192.168.4.1";

    /**
     * ESP32-S3的WebSocket端口
     */
    private int websocketPort = 82;

    /**
     * ESP32-S3的视频流端口
     */
    private int videoPort = 81;

    /**
     * ESP32-S3的命令端口 (HTTP)
     */
    private int commandPort = 8080;

    /**
     * WebSocket连接端点路径
     */
    private String websocketEndpoint = "/ws/car";

    // ================ 超时和重试配置 ================

    /**
     * WebSocket连接超时时间 (毫秒)
     */
    private int timeout = 10000;

    /**
     * WebSocket重连间隔 (毫秒)
     */
    private int websocketReconnectInterval = 5000;

    /**
     * 命令发送超时时间 (毫秒)
     */
    private int commandTimeout = 3000;

    /**
     * 最大重试次数
     */
    private int maxRetryCount = 3;

    // ================ 硬件控制配置 ================

    /**
     * 是否跳过STM32 (直接ESP32控制)
     */
    private boolean skipStm32 = true;

    /**
     * 电机最大速度 (0-255)
     */
    private int maxMotorSpeed = 255;

    /**
     * 电机最小速度 (0-255)
     */
    private int minMotorSpeed = 0;

    /**
     * 默认速度 (0-255)
     */
    private int defaultSpeed = 150;

    /**
     * 转向速度比例 (0.0-1.0)
     */
    private double turnSpeedRatio = 0.7;

    /**
     * 心跳发送间隔 (毫秒)
     */
    private int heartbeatInterval = 10000;

    // ================ 其他配置（从其他prefix读取，这里定义属性但不绑定） ================

    /**
     * 超声波传感器启用状态（从car.sensors.ultrasonic.enabled读取）
     * 注意：这个属性不会通过@ConfigurationProperties自动绑定
     * 需要在其他地方通过@Value注入
     */
    private boolean ultrasonicEnabled = true;

    /**
     * 最小安全距离（从car.safety.min-safe-distance读取）
     */
    private int minSafeDistance = 15;

    /**
     * 障碍物警报距离（从car.safety.obstacle-alert-distance读取）
     */
    private int obstacleAlertDistance = 30;

    // ================ 辅助方法 ================

    /**
     * 获取完整的WebSocket URL
     */
    public String getWebSocketUrl() {
        if (host == null || host.trim().isEmpty()) {
            return null;
        }
        // 确保websocketEndpoint以/开头
        String endpoint = websocketEndpoint.startsWith("/") ?
                         websocketEndpoint : "/" + websocketEndpoint;
        return "ws://" + host + ":" + websocketPort + endpoint;
    }

    /**
     * 获取视频流URL
     */
    public String getVideoStreamUrl() {
        if (host == null || host.trim().isEmpty()) {
            return null;
        }
        return "http://" + host + ":" + videoPort + "/stream";
    }

    /**
     * 获取快照URL
     */
    public String getSnapshotUrl() {
        if (host == null || host.trim().isEmpty()) {
            return null;
        }
        return "http://" + host + ":" + commandPort + "/capture";
    }

    /**
     * 获取HTTP命令URL
     * @param path 请求路径，如 /motor/forward
     */
    public String getCommandUrl(String path) {
        if (host == null || host.trim().isEmpty()) {
            return null;
        }
        // 确保path以/开头
        String formattedPath = path.startsWith("/") ? path : "/" + path;
        return "http://" + host + ":" + commandPort + formattedPath;
    }

    /**
     * 获取心跳间隔 (秒)
     */
    public int getHeartbeatIntervalSeconds() {
        return heartbeatInterval / 1000;
    }

    /**
     * 获取重连间隔（兼容方法，返回websocketReconnectInterval）
     */
    public int getReconnectInterval() {
        return websocketReconnectInterval;
    }

    /**
     * 验证配置是否有效
     * 注意：模拟模式下不验证host和端口
     */
    public boolean isValid() {
        // 如果是模拟模式，配置总是有效的
        if (simulated || !enabled) {
            return true;
        }

        // 真实硬件模式下需要验证
        return host != null && !host.trim().isEmpty() &&
               websocketPort > 0 && websocketPort <= 65535 &&
               videoPort > 0 && videoPort <= 65535 &&
               commandPort > 0 && commandPort <= 65535;
    }

    /**
     * 判断是否应该运行模拟模式
     */
    public boolean shouldRunSimulation() {
        return simulated || !enabled;
    }

    /**
     * 获取配置信息摘要
     */
    public String getSummary() {
        return String.format(
            "Hardware Config: Mode=%s, Host=%s, WebSocket=%s, Video=%d, Enabled=%b, Simulated=%b, AutoConnect=%b, AutoReconnect=%b",
            shouldRunSimulation() ? "SIMULATED" : "REAL",
            host,
            getWebSocketUrl(),
            videoPort,
            enabled,
            simulated,
            autoConnect,
            autoReconnect
        );
    }

    /**
     * 获取详细的配置信息
     */
    public String getDetailedInfo() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== 硬件配置信息 ===\n");
        sb.append(String.format("运行模式: %s\n", shouldRunSimulation() ? "模拟模式" : "真实硬件模式"));
        sb.append(String.format("启用状态: %s\n", enabled ? "已启用" : "已禁用"));
        sb.append(String.format("模拟模式: %s\n", simulated ? "是" : "否"));
        sb.append(String.format("主机地址: %s\n", host));
        sb.append(String.format("WebSocket端口: %d\n", websocketPort));
        sb.append(String.format("视频流端口: %d\n", videoPort));
        sb.append(String.format("命令端口: %d\n", commandPort));
        sb.append(String.format("WebSocket端点: %s\n", websocketEndpoint));
        sb.append(String.format("WebSocket URL: %s\n", getWebSocketUrl()));
        sb.append(String.format("视频流URL: %s\n", getVideoStreamUrl()));
        sb.append(String.format("自动连接: %s\n", autoConnect ? "是" : "否"));
        sb.append(String.format("自动重连: %s\n", autoReconnect ? "是" : "否"));
        sb.append(String.format("连接超时: %dms\n", timeout));
        sb.append(String.format("命令超时: %dms\n", commandTimeout));
        sb.append(String.format("重连间隔: %dms\n", websocketReconnectInterval));
        sb.append(String.format("最大重试次数: %d\n", maxRetryCount));
        sb.append(String.format("心跳间隔: %dms\n", heartbeatInterval));
        sb.append(String.format("跳过STM32: %s\n", skipStm32 ? "是" : "否"));
        sb.append(String.format("电机速度范围: %d-%d\n", minMotorSpeed, maxMotorSpeed));
        sb.append(String.format("默认速度: %d\n", defaultSpeed));
        sb.append(String.format("转向速度比例: %.2f\n", turnSpeedRatio));
        sb.append(String.format("配置有效性: %s\n", isValid() ? "有效" : "无效"));
        return sb.toString();
    }

    /**
     * 获取简化配置信息（用于日志）
     */
    public Map<String, Object> getSimplifiedInfo() {
        Map<String, Object> info = new HashMap<>();
        info.put("mode", shouldRunSimulation() ? "SIMULATED" : "REAL");
        info.put("enabled", enabled);
        info.put("simulated", simulated);
        info.put("host", host);
        info.put("webSocketUrl", getWebSocketUrl());
        info.put("videoStreamUrl", getVideoStreamUrl());
        info.put("autoConnect", autoConnect);
        info.put("autoReconnect", autoReconnect);
        info.put("valid", isValid());
        return info;
    }
}