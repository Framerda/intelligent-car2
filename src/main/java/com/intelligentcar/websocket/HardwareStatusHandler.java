package com.intelligentcar.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.intelligentcar.model.CarSensorData;
import com.intelligentcar.service.CarHardwareService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket硬件状态处理器
 * 负责处理前端与硬件状态相关的WebSocket通信
 */
@Component
public class HardwareStatusHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(HardwareStatusHandler.class);

    private final CarHardwareService carHardwareService;
    private final ObjectMapper objectMapper;

    // 存储所有连接的WebSocket会话
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    // 最后发送的状态数据
    private Map<String, Object> lastStatusData = new HashMap<>();
    private Map<String, Object> lastSensorData = new HashMap<>();
    private Map<String, Object> lastConnectionStats = new HashMap<>();

    @Autowired
    public HardwareStatusHandler(CarHardwareService carHardwareService) {
        this.carHardwareService = carHardwareService;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

        // 初始化最后状态数据
        initializeLastStatusData();
    }

    /**
     * WebSocket连接建立时的回调
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String sessionId = session.getId();
        sessions.put(sessionId, session);

        log.info("硬件状态WebSocket连接已建立: {}", sessionId);

        // 发送欢迎消息
        sendWelcomeMessage(session);

        // 发送当前状态
        sendCurrentStatus(session);

        // 发送连接统计信息
        sendConnectionStats(session);

        // 发送最后传感器数据
        sendLastSensorData(session);
    }

    /**
     * WebSocket收到消息时的回调
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        String sessionId = session.getId();

        log.debug("收到硬件状态WebSocket消息 [{}]: {}", sessionId, payload);

        try {
            Map<?, ?> request = objectMapper.readValue(payload, Map.class);
            String type = request.get("type") != null ? request.get("type").toString() : "";
            String action = request.get("action") != null ? request.get("action").toString() : "";

            handleClientRequest(session, type, action, request);

        } catch (Exception e) {
            log.error("处理硬件状态WebSocket消息失败: {}", e.getMessage(), e);
            sendErrorMessage(session, "处理消息失败: " + e.getMessage());
        }
    }

    /**
     * WebSocket连接关闭时的回调
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String sessionId = session.getId();
        sessions.remove(sessionId);

        log.info("硬件状态WebSocket连接已关闭: {} - {}", sessionId, status);
    }

    /**
     * 处理客户端请求
     */
    private void handleClientRequest(WebSocketSession session, String type, String action, Map<?, ?> request) {
        switch (type.toUpperCase()) {
            case "GET_STATUS":
                handleGetStatus(session);
                break;

            case "GET_SENSORS":
                handleGetSensors(session);
                break;

            case "GET_CONNECTION_STATS":
                handleGetConnectionStats(session);
                break;

            case "GET_HARDWARE_INFO":
                handleGetHardwareInfo(session);
                break;

            case "CONTROL":
                handleControlRequest(session, action, request);
                break;

            case "PING":
                handlePing(session);
                break;

            default:
                sendErrorMessage(session, "未知的请求类型: " + type);
                break;
        }
    }

    /**
     * 处理获取状态请求
     */
    private void handleGetStatus(WebSocketSession session) {
        Map<String, Object> status = getCurrentStatusData();
        sendJsonMessage(session, status);
    }

    /**
     * 处理获取传感器数据请求
     */
    private void handleGetSensors(WebSocketSession session) {
        CarSensorData sensorData = carHardwareService.getLastSensorData();
        Map<String, Object> response = new HashMap<>();
        response.put("type", "SENSOR_DATA");
        response.put("data", sensorData);
        response.put("timestamp", LocalDateTime.now());

        sendJsonMessage(session, response);
    }

    /**
     * 处理获取连接统计请求
     */
    private void handleGetConnectionStats(WebSocketSession session) {
        Map<String, Object> stats = carHardwareService.getConnectionStats();
        Map<String, Object> response = new HashMap<>();
        response.put("type", "CONNECTION_STATS");
        response.put("stats", stats);
        response.put("timestamp", LocalDateTime.now());

        sendJsonMessage(session, response);
    }

    /**
     * 处理获取硬件信息请求
     */
    private void handleGetHardwareInfo(WebSocketSession session) {
        Map<String, Object> hardwareInfo = new HashMap<>();
        hardwareInfo.put("type", "HARDWARE_INFO");
        hardwareInfo.put("timestamp", LocalDateTime.now());

        // 添加硬件信息
        hardwareInfo.put("hardwareName", "ESP32-S3智能小车");
        hardwareInfo.put("hardwareVersion", "1.0.0");
        hardwareInfo.put("controller", "ESP32-S3-N16R8");
        hardwareInfo.put("camera", "200万像素摄像头模组");
        hardwareInfo.put("motorDriver", "TB6612FNG双路直流电机驱动模块");
        hardwareInfo.put("sensors", new String[]{"超声波传感器", "IMU (正点原子MS6DSV)", "电池电压检测"});
        hardwareInfo.put("communication", new String[]{"WiFi", "WebSocket", "MJPEG视频流"});
        hardwareInfo.put("features", new String[]{"实时图传", "动态避障", "远程遥控", "传感器监控"});

        sendJsonMessage(session, hardwareInfo);
    }

    /**
     * 处理控制请求
     */
    private void handleControlRequest(WebSocketSession session, String action, Map<?, ?> request) {
        switch (action.toUpperCase()) {
            case "CONNECT":
                handleConnectRequest(session);
                break;

            case "DISCONNECT":
                handleDisconnectRequest(session);
                break;

            case "RECONNECT":
                handleReconnectRequest(session);
                break;

            case "EMERGENCY_STOP":
                handleEmergencyStop(session);
                break;

            case "RESTART_HEARTBEAT":
                handleRestartHeartbeat(session);
                break;

            case "GET_CONFIG":
                handleGetConfig(session);
                break;

            default:
                sendErrorMessage(session, "未知的控制动作: " + action);
                break;
        }
    }

    /**
     * 处理连接请求
     */
    private void handleConnectRequest(WebSocketSession session) {
        try {
            carHardwareService.connectToHardware();
            sendSuccessMessage(session, "已发送连接请求");
        } catch (Exception e) {
            sendErrorMessage(session, "连接请求失败: " + e.getMessage());
        }
    }

    /**
     * 处理断开连接请求
     */
    private void handleDisconnectRequest(WebSocketSession session) {
        try {
            carHardwareService.disconnectFromHardware();
            sendSuccessMessage(session, "已断开硬件连接");
        } catch (Exception e) {
            sendErrorMessage(session, "断开连接失败: " + e.getMessage());
        }
    }

    /**
     * 处理重新连接请求
     */
    private void handleReconnectRequest(WebSocketSession session) {
        try {
            carHardwareService.reconnect();
            sendSuccessMessage(session, "已发送重新连接请求");
        } catch (Exception e) {
            sendErrorMessage(session, "重新连接失败: " + e.getMessage());
        }
    }

    /**
     * 处理紧急停止请求
     */
    private void handleEmergencyStop(WebSocketSession session) {
        try {
            boolean success = carHardwareService.emergencyStop();
            if (success) {
                sendSuccessMessage(session, "紧急停止指令已发送");
            } else {
                sendErrorMessage(session, "紧急停止指令发送失败");
            }
        } catch (Exception e) {
            sendErrorMessage(session, "紧急停止失败: " + e.getMessage());
        }
    }

    /**
     * 处理重启心跳请求
     */
    private void handleRestartHeartbeat(WebSocketSession session) {
        // 这里需要CarHardwareService提供重启心跳的方法
        // 暂时发送不支持的消息
        sendErrorMessage(session, "重启心跳功能暂未实现");
    }

    /**
     * 处理获取配置请求
     */
    private void handleGetConfig(WebSocketSession session) {
        // 这里需要获取硬件配置
        // 暂时发送不支持的消息
        sendErrorMessage(session, "获取配置功能暂未实现");
    }

    /**
     * 处理Ping请求
     */
    private void handlePing(WebSocketSession session) {
        Map<String, Object> pong = new HashMap<>();
        pong.put("type", "PONG");
        pong.put("timestamp", LocalDateTime.now());
        pong.put("serverTime", System.currentTimeMillis());

        sendJsonMessage(session, pong);
    }

    /**
     * 发送欢迎消息
     */
    private void sendWelcomeMessage(WebSocketSession session) {
        Map<String, Object> welcome = new HashMap<>();
        welcome.put("type", "WELCOME");
        welcome.put("message", "欢迎连接到智能小车硬件状态服务");
        welcome.put("timestamp", LocalDateTime.now());
        welcome.put("version", "1.0.0");
        welcome.put("supportedActions", new String[]{
                "GET_STATUS", "GET_SENSORS", "GET_CONNECTION_STATS",
                "GET_HARDWARE_INFO", "PING", "CONNECT", "DISCONNECT",
                "RECONNECT", "EMERGENCY_STOP"
        });

        sendJsonMessage(session, welcome);
    }

    /**
     * 发送当前状态
     */
    private void sendCurrentStatus(WebSocketSession session) {
        Map<String, Object> status = getCurrentStatusData();
        sendJsonMessage(session, status);
    }

    /**
     * 发送连接统计信息
     */
    private void sendConnectionStats(WebSocketSession session) {
        Map<String, Object> stats = carHardwareService.getConnectionStats();
        Map<String, Object> response = new HashMap<>();
        response.put("type", "CONNECTION_STATS");
        response.put("stats", stats);
        response.put("timestamp", LocalDateTime.now());

        sendJsonMessage(session, response);

        // 更新最后连接统计
        lastConnectionStats = stats;
    }

    /**
     * 发送最后传感器数据
     */
    private void sendLastSensorData(WebSocketSession session) {
        CarSensorData sensorData = carHardwareService.getLastSensorData();
        Map<String, Object> response = new HashMap<>();
        response.put("type", "SENSOR_DATA");
        response.put("data", sensorData);
        response.put("timestamp", LocalDateTime.now());

        sendJsonMessage(session, response);

        // 转换为Map并保存
        try {
            String json = objectMapper.writeValueAsString(sensorData);
            lastSensorData = objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            log.error("转换传感器数据失败: {}", e.getMessage());
        }
    }

    /**
     * 获取当前状态数据
     */
    private Map<String, Object> getCurrentStatusData() {
        Map<String, Object> status = new HashMap<>();
        status.put("type", "STATUS");
        status.put("timestamp", LocalDateTime.now());
        status.put("hardwareConnected", carHardwareService.isConnected());
        status.put("sessionsCount", sessions.size());
        status.put("serviceStatus", "RUNNING");
        status.put("lastUpdate", LocalDateTime.now());

        // 添加硬件连接状态
        CarSensorData sensorData = carHardwareService.getLastSensorData();
        status.put("sensorDataAvailable", sensorData != null);

        if (sensorData != null) {
            status.put("frontDistance", sensorData.getFrontDistance());
            status.put("batteryLevel", sensorData.getBatteryLevel());
            status.put("carStatus", sensorData.getCarStatus());
        }

        return status;
    }

    /**
     * 发送成功消息
     */
    private void sendSuccessMessage(WebSocketSession session, String message) {
        Map<String, Object> success = new HashMap<>();
        success.put("type", "SUCCESS");
        success.put("message", message);
        success.put("timestamp", LocalDateTime.now());

        sendJsonMessage(session, success);
    }

    /**
     * 发送错误消息
     */
    private void sendErrorMessage(WebSocketSession session, String error) {
        Map<String, Object> errorMsg = new HashMap<>();
        errorMsg.put("type", "ERROR");
        errorMsg.put("error", error);
        errorMsg.put("timestamp", LocalDateTime.now());

        sendJsonMessage(session, errorMsg);
    }

    /**
     * 发送JSON消息
     */
    private void sendJsonMessage(WebSocketSession session, Map<String, Object> data) {
        try {
            String json = objectMapper.writeValueAsString(data);
            session.sendMessage(new TextMessage(json));
        } catch (IOException e) {
            log.error("发送JSON消息失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 广播消息给所有连接
     */
    private void broadcastMessage(Map<String, Object> data) {
        String json;
        try {
            json = objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            log.error("序列化广播消息失败: {}", e.getMessage(), e);
            return;
        }

        TextMessage message = new TextMessage(json);
        for (WebSocketSession session : sessions.values()) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(message);
                } catch (IOException e) {
                    log.error("广播消息失败 [{}]: {}", session.getId(), e.getMessage());
                }
            }
        }
    }

    /**
     * 初始化最后状态数据
     */
    private void initializeLastStatusData() {
        lastStatusData.put("hardwareConnected", false);
        lastStatusData.put("lastUpdate", LocalDateTime.now());
        lastStatusData.put("serviceStatus", "INITIALIZING");
    }

    /**
     * 更新最后状态数据
     */
    public void updateLastStatusData() {
        lastStatusData = getCurrentStatusData();
    }

    /**
     * 定时广播状态更新
     */
    @Scheduled(fixedRate = 1000) // 每秒广播一次
    public void broadcastStatusUpdate() {
        if (sessions.isEmpty()) {
            return;
        }

        Map<String, Object> status = getCurrentStatusData();
        broadcastMessage(status);

        // 更新最后状态数据
        lastStatusData = status;
    }

    /**
     * 定时广播传感器数据
     */
    @Scheduled(fixedRate = 500) // 每500毫秒广播一次
    public void broadcastSensorDataUpdate() {
        if (sessions.isEmpty()) {
            return;
        }

        CarSensorData sensorData = carHardwareService.getLastSensorData();
        if (sensorData != null) {
            Map<String, Object> response = new HashMap<>();
            response.put("type", "SENSOR_UPDATE");
            response.put("data", sensorData);
            response.put("timestamp", LocalDateTime.now());

            broadcastMessage(response);

            // 更新最后传感器数据
            try {
                String json = objectMapper.writeValueAsString(sensorData);
                lastSensorData = objectMapper.readValue(json, Map.class);
            } catch (Exception e) {
                log.error("更新最后传感器数据失败: {}", e.getMessage());
            }
        }
    }

    /**
     * 定时广播连接统计
     */
    @Scheduled(fixedRate = 5000) // 每5秒广播一次
    public void broadcastConnectionStatsUpdate() {
        if (sessions.isEmpty()) {
            return;
        }

        Map<String, Object> stats = carHardwareService.getConnectionStats();
        Map<String, Object> response = new HashMap<>();
        response.put("type", "CONNECTION_STATS_UPDATE");
        response.put("stats", stats);
        response.put("timestamp", LocalDateTime.now());

        broadcastMessage(response);

        // 更新最后连接统计
        lastConnectionStats = stats;
    }

    /**
     * 获取活跃会话数量
     */
    public int getActiveSessionCount() {
        return sessions.size();
    }

    /**
     * 获取所有会话ID
     */
    public java.util.Set<String> getSessionIds() {
        return sessions.keySet();
    }

    /**
     * 关闭所有连接
     */
    public void closeAllConnections() {
        for (WebSocketSession session : sessions.values()) {
            try {
                if (session.isOpen()) {
                    session.close(CloseStatus.NORMAL);
                }
            } catch (IOException e) {
                log.error("关闭WebSocket会话失败: {}", e.getMessage(), e);
            }
        }
        sessions.clear();
    }
}