package com.intelligentcar.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.intelligentcar.config.HardwareConfig;
import com.intelligentcar.exception.HardwareException;
import com.intelligentcar.model.HardwareCommand;
import com.intelligentcar.model.CarSensorData;
import com.intelligentcar.util.CommandParser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 硬件服务类 - 核心
 * 负责管理与ESP32-S3的WebSocket连接和通信
 */
@Slf4j
@Service
public class CarHardwareService extends TextWebSocketHandler {

    // 依赖注入
    private final HardwareConfig hardwareConfig;
    private final CommandParser commandParser;
    private final ObjectMapper objectMapper;

    // WebSocket相关
    private WebSocketClient webSocketClient;
    private WebSocketSession hardwareSession;
    private final AtomicBoolean isConnected = new AtomicBoolean(false);
    private final AtomicInteger connectionAttempts = new AtomicInteger(0);
    private final AtomicBoolean isConnecting = new AtomicBoolean(false);

    // 数据存储
    private CarSensorData lastSensorData;
    private final Map<String, HardwareCommand> pendingCommands = new ConcurrentHashMap<>();
    private final Map<String, CountDownLatch> commandLatches = new ConcurrentHashMap<>();
    private final Map<String, Object> commandResponses = new ConcurrentHashMap<>();

    // 模拟模式相关
    private ScheduledExecutorService scheduledExecutor;

    // 模拟模式状态
    private final AtomicBoolean isSimulationMode = new AtomicBoolean(false);
    private final AtomicBoolean simulationRunning = new AtomicBoolean(false);
    private String simulationLevel = "INTERMEDIATE"; // 模拟级别：BASIC, INTERMEDIATE, ADVANCED

    // 统计信息
    private long totalCommandsSent = 0;
    private long totalCommandsFailed = 0;
    private long totalBytesReceived = 0;
    private long totalBytesSent = 0;
    private LocalDateTime lastConnectionTime;
    private LocalDateTime lastHeartbeatTime;
    private LocalDateTime lastSensorUpdateTime;

    // 模拟状态
    private String simulatedCarStatus = "IDLE";
    private double simulatedSpeed = 0.0;
    private double simulatedFrontDistance = 150.0;
    private double simulatedLeftDistance = 50.0;
    private double simulatedRightDistance = 50.0;

    // 心跳相关
    private final AtomicBoolean heartbeatRunning = new AtomicBoolean(false);
    private Thread heartbeatThread;

    @Autowired
    public CarHardwareService(HardwareConfig hardwareConfig,
                              CommandParser commandParser) {
        this.hardwareConfig = hardwareConfig;
        this.commandParser = commandParser;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.lastSensorData = CarSensorData.createDefault();
    }

    /**
     * 检查是否为模拟模式
     */
    private boolean isSimulationMode() {
        // 如果已经确定为模拟模式，直接返回true
        if (isSimulationMode.get()) {
            return true;
        }

        // 根据配置判断是否为模拟模式
        boolean shouldBeSimulation = hardwareConfig.isSimulated() || !hardwareConfig.isEnabled();

        // 如果配置发生变化，更新状态
        if (shouldBeSimulation != isSimulationMode.get()) {
            isSimulationMode.set(shouldBeSimulation);
            if (shouldBeSimulation) {
                log.info("切换到模拟模式");
            } else {
                log.info("切换到真实硬件模式");
            }
        }

        return isSimulationMode.get();
    }

    /**
     * 初始化方法 - 在Spring容器启动后调用
     */
    @PostConstruct
    public void init() {
        log.info("CarHardwareService初始化...");
        log.info("硬件配置: {}", hardwareConfig.getSummary());

        // 根据配置决定运行模式
        if (isSimulationMode()) {
            log.info("启动模拟模式（{}级），不连接真实硬件", simulationLevel);
            startSimulationMode();
            isConnected.set(true); // 模拟模式下标记为已连接
            isSimulationMode.set(true);
        } else if (hardwareConfig.isEnabled() && !hardwareConfig.isSimulated()) {
            // 只有配置了启用真实硬件且不是模拟模式时才连接
            log.info("启动真实硬件连接模式");
            connectToHardware();
        } else {
            // 否则也进入模拟模式
            log.info("硬件连接配置异常，启动模拟模式");
            startSimulationMode();
            isConnected.set(true);
            isSimulationMode.set(true);
        }
    }

    /**
     * 销毁方法 - 在Spring容器销毁前调用
     */
    @PreDestroy
    public void destroy() {
        log.info("关闭CarHardwareService...");

        // 停止模拟模式
        if (isSimulationMode()) {
            log.info("停止模拟模式");
            stopSimulationMode();
        } else {
            // 停止真实硬件连接
            stopHeartbeat();
            disconnectFromHardware();
        }
    }

    /**
     * 启动模拟模式
     */
    private void startSimulationMode() {
        if (simulationRunning.get()) {
            log.warn("模拟模式已经在运行");
            return;
        }

        log.info("启动中级模拟模式");
        simulationRunning.set(true);
        isSimulationMode.set(true);

        scheduledExecutor = Executors.newSingleThreadScheduledExecutor();

        // 每2秒生成一次模拟数据（根据配置文件中的sensors.update-interval调整）
        scheduledExecutor.scheduleAtFixedRate(() -> {
            if (simulationRunning.get()) {
                try {
                    CarSensorData simulatedData = generateIntermediateSimulatedSensorData();
                    broadcastSensorData(simulatedData);
                } catch (Exception e) {
                    log.error("生成模拟数据失败: {}", e.getMessage(), e);
                }
            }
        }, 0, 2, TimeUnit.SECONDS);

        // 模拟心跳
        scheduledExecutor.scheduleAtFixedRate(() -> {
            if (simulationRunning.get()) {
                broadcastHeartbeatStatus();
            }
        }, 5, 10, TimeUnit.SECONDS);

        log.info("模拟模式已启动，将生成动态传感器数据");
    }

    /**
     * 停止模拟模式
     */
    private void stopSimulationMode() {
        simulationRunning.set(false);

        if (scheduledExecutor != null && !scheduledExecutor.isShutdown()) {
            log.info("关闭模拟模式定时任务");
            scheduledExecutor.shutdown();
            try {
                if (!scheduledExecutor.awaitTermination(3, TimeUnit.SECONDS)) {
                    scheduledExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduledExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * 生成中级模拟传感器数据
     */
    private CarSensorData generateIntermediateSimulatedSensorData() {
        CarSensorData simulatedData = new CarSensorData();
        simulatedData.setTimestamp(LocalDateTime.now());

        // 根据当前模拟状态生成相关数据
        switch (simulatedCarStatus) {
            case "MOVING_FORWARD":
                // 前进时，前方距离逐渐减小，速度增加
                simulatedFrontDistance = Math.max(20.0, simulatedFrontDistance - (Math.random() * 3 + 1));
                simulatedSpeed = Math.min(120.0, simulatedSpeed + (Math.random() * 5));
                break;

            case "MOVING_BACKWARD":
                // 后退时，后方距离逐渐减小，速度增加（绝对值）
                simulatedRightDistance = Math.max(15.0, simulatedRightDistance - (Math.random() * 2 + 0.5));
                simulatedSpeed = Math.max(-100.0, simulatedSpeed - (Math.random() * 3 + 1));
                break;

            case "TURNING_LEFT":
                // 左转时，左侧距离减小，右侧距离增大，速度适中
                simulatedLeftDistance = Math.max(25.0, simulatedLeftDistance - (Math.random() * 1.5));
                simulatedRightDistance = Math.min(150.0, simulatedRightDistance + (Math.random() * 2));
                simulatedSpeed = Math.min(80.0, Math.max(30.0, simulatedSpeed * 0.8));
                break;

            case "TURNING_RIGHT":
                // 右转时，右侧距离减小，左侧距离增大，速度适中
                simulatedRightDistance = Math.max(25.0, simulatedRightDistance - (Math.random() * 1.5));
                simulatedLeftDistance = Math.min(150.0, simulatedLeftDistance + (Math.random() * 2));
                simulatedSpeed = Math.min(80.0, Math.max(30.0, simulatedSpeed * 0.8));
                break;

            case "EMERGENCY_STOP":
                // 紧急停止时，速度快速降为0，距离不变
                simulatedSpeed = simulatedSpeed * 0.7; // 快速减速
                if (Math.abs(simulatedSpeed) < 5.0) {
                    simulatedSpeed = 0.0;
                    simulatedCarStatus = "STOPPED";
                }
                break;

            case "STOPPED":
                // 停止时，速度保持为0，距离逐渐恢复（模拟环境变化）
                simulatedSpeed = 0.0;
                simulatedFrontDistance = Math.min(200.0, simulatedFrontDistance + (Math.random() * 0.5));
                simulatedLeftDistance = Math.min(100.0, simulatedLeftDistance + (Math.random() * 0.3));
                simulatedRightDistance = Math.min(100.0, simulatedRightDistance + (Math.random() * 0.3));
                break;

            default: // IDLE
                // 空闲时，数据轻微波动
                simulatedFrontDistance = 80.0 + (Math.random() * 40);
                simulatedLeftDistance = 40.0 + (Math.random() * 30);
                simulatedRightDistance = 40.0 + (Math.random() * 30);
                simulatedSpeed = 0.0;
                break;
        }

        // 设置传感器数据
        simulatedData.setFrontDistance(simulatedFrontDistance);
        simulatedData.setLeftDistance(simulatedLeftDistance);
        simulatedData.setRightDistance(simulatedRightDistance);
        simulatedData.setSpeed(simulatedSpeed);
        simulatedData.setCarStatus(simulatedCarStatus);

        // 其他模拟数据
        simulatedData.setBatteryLevel(75.0 + (Math.random() * 20));  // 电量在75%-95%之间
        simulatedData.setBatteryVoltage(11.2 + (Math.random() * 0.6));  // 电压11.2V-11.8V
        simulatedData.setTemperature(26.0 + (Math.random() * 8));  // 温度26-34度

        // 根据速度设置电机PWM值
        if (simulatedSpeed > 0) {
            simulatedData.setLeftMotorSpeed(150 + (int)(simulatedSpeed));
            simulatedData.setRightMotorSpeed(150 + (int)(simulatedSpeed));
        } else if (simulatedSpeed < 0) {
            simulatedData.setLeftMotorSpeed(100 + (int)(-simulatedSpeed));
            simulatedData.setRightMotorSpeed(100 + (int)(-simulatedSpeed));
        } else {
            simulatedData.setLeftMotorSpeed(0);
            simulatedData.setRightMotorSpeed(0);
        }

        // 更新最后传感器数据
        this.lastSensorData = simulatedData;
        this.lastSensorUpdateTime = LocalDateTime.now();

        return simulatedData;
    }

    /**
     * 连接到硬件（ESP32-S3） - 模拟模式下跳过
     */
    public synchronized void connectToHardware() {
        // 模拟模式下跳过硬件连接
        if (isSimulationMode()) {
            log.info("模拟模式，跳过真实硬件连接");
            return;
        }

        if (isConnecting.get() || isConnected.get()) {
            log.debug("已经在连接或已连接，跳过连接请求");
            return;
        }

        isConnecting.set(true);
        connectionAttempts.incrementAndGet();

        try {
            String webSocketUrl = hardwareConfig.getWebSocketUrl();
            log.info("尝试连接到硬件: {}", webSocketUrl);

            if (webSocketUrl == null || webSocketUrl.isEmpty()) {
                log.error("WebSocket URL未配置");
                throw new HardwareException("WebSocket URL未配置", "ESP32-S3", "CONFIG_ERROR");
            }

            WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
            headers.add("User-Agent", "IntelligentCar-JavaClient/1.0");
            headers.add("Client-Type", "Java-Backend");

            webSocketClient = new StandardWebSocketClient();
            webSocketClient.execute(this, headers, URI.create(webSocketUrl));

            // 等待连接建立
            int attempts = 0;
            while (attempts < 50 && !isConnected.get()) { // 等待最多5秒
                Thread.sleep(100);
                attempts++;
            }

            if (isConnected.get()) {
                log.info("成功连接到硬件");
                lastConnectionTime = LocalDateTime.now();
                broadcastConnectionStatus(true);
            } else {
                log.warn("连接硬件超时");
                throw new HardwareException("连接硬件超时", "ESP32-S3", "CONNECT_TIMEOUT");
            }

        } catch (Exception e) {
            log.error("连接硬件失败: {}", e.getMessage(), e);
            isConnected.set(false);
            broadcastConnectionStatus(false);
            scheduleReconnect();
            throw HardwareException.connectionFailed("ESP32-S3", e.getMessage());
        } finally {
            isConnecting.set(false);
        }
    }

    /**
     * 断开与硬件的连接 - 模拟模式下跳过
     */
    public synchronized void disconnectFromHardware() {
        // 模拟模式下跳过
        if (isSimulationMode()) {
            log.info("模拟模式，无真实硬件连接可断开");
            return;
        }

        if (hardwareSession != null && hardwareSession.isOpen()) {
            try {
                log.info("断开与硬件的连接");
                hardwareSession.close(CloseStatus.NORMAL);
            } catch (IOException e) {
                log.error("关闭WebSocket连接失败: {}", e.getMessage(), e);
            }
        }

        isConnected.set(false);
        hardwareSession = null;
        broadcastConnectionStatus(false);
    }

    /**
     * 重新连接硬件 - 模拟模式下跳过
     */
    public void reconnect() {
        // 模拟模式下跳过
        if (isSimulationMode()) {
            log.info("模拟模式，跳过重连");
            return;
        }

        log.info("尝试重新连接到硬件");
        disconnectFromHardware();

        try {
            Thread.sleep(hardwareConfig.getReconnectInterval());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        connectToHardware();
    }

    /**
     * 发送硬件指令 - 模拟模式下执行模拟命令
     */
    public boolean sendCommand(HardwareCommand command) {
        // 模拟模式下执行模拟命令
        if (isSimulationMode()) {
            return simulateCommand(command);
        }

        // 真实硬件发送逻辑
        if (!isConnected.get() || hardwareSession == null) {
            log.warn("硬件未连接，无法发送指令: {}", command.getType());
            broadcastCommandStatus(command, "FAILED", "硬件未连接");
            return false;
        }

        try {
            String commandJson = commandParser.commandToJson(command);
            TextMessage message = new TextMessage(commandJson);

            log.debug("发送硬件指令: {}", commandJson);
            hardwareSession.sendMessage(message);

            totalCommandsSent++;
            totalBytesSent += commandJson.length();

            // 如果需要确认，添加到待处理列表
            if (command.getRequireAck() != null && command.getRequireAck()) {
                pendingCommands.put(command.getCommandId(), command);
                CountDownLatch latch = new CountDownLatch(1);
                commandLatches.put(command.getCommandId(), latch);

                // 等待确认或超时
                boolean ackReceived = latch.await(hardwareConfig.getCommandTimeout(), TimeUnit.MILLISECONDS);

                if (ackReceived) {
                    log.debug("指令 {} 收到确认", command.getCommandId());
                    pendingCommands.remove(command.getCommandId());
                    commandLatches.remove(command.getCommandId());
                    broadcastCommandStatus(command, "SUCCESS", "指令执行成功");
                    return true;
                } else {
                    log.warn("指令 {} 确认超时", command.getCommandId());
                    pendingCommands.remove(command.getCommandId());
                    commandLatches.remove(command.getCommandId());
                    broadcastCommandStatus(command, "TIMEOUT", "指令确认超时");
                    totalCommandsFailed++;
                    return false;
                }
            } else {
                broadcastCommandStatus(command, "SENT", "指令已发送（无需确认）");
                return true;
            }

        } catch (IOException e) {
            log.error("发送指令失败: {}", e.getMessage(), e);
            broadcastCommandStatus(command, "FAILED", "发送失败: " + e.getMessage());
            totalCommandsFailed++;
            return false;
        } catch (InterruptedException e) {
            log.error("等待指令确认被中断: {}", e.getMessage(), e);
            Thread.currentThread().interrupt();
            broadcastCommandStatus(command, "INTERRUPTED", "等待确认被中断");
            totalCommandsFailed++;
            return false;
        }
    }

    /**
     * 模拟执行指令
     */
    private boolean simulateCommand(HardwareCommand command) {
        log.info("模拟执行指令: {} - {}", command.getType(), command.getAction());

        // 记录发送的指令数量
        totalCommandsSent++;

        try {
            // 模拟指令执行延迟（50-150ms）
            int delay = 50 + (int)(Math.random() * 100);
            Thread.sleep(delay);

            // 根据指令类型更新模拟状态
            switch (command.getType()) {
                case "MOTOR":
                case "CONTROL":
                    handleSimulatedMotorCommand(command);
                    break;
                case "SENSOR_QUERY":
                    // 返回当前模拟传感器数据
                    broadcastSensorData(lastSensorData);
                    break;
                case "HEARTBEAT":
                    // 模拟心跳响应
                    simulateHeartbeatResponse(command);
                    break;
                case "EMERGENCY_STOP":
                    // 模拟紧急停止
                    simulatedCarStatus = "EMERGENCY_STOP";
                    simulatedSpeed = simulatedSpeed * 0.5; // 立即减速50%
                    break;
                default:
                    log.debug("模拟执行未知指令类型: {}", command.getType());
            }

            // 模拟指令成功响应
            broadcastCommandStatus(command, "SIMULATED_SUCCESS",
                                 String.format("指令在模拟模式中执行成功（延迟%dms）", delay));
            return true;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            broadcastCommandStatus(command, "SIMULATED_ERROR",
                                  "指令模拟执行被中断");
            totalCommandsFailed++;
            return false;
        } catch (Exception e) {
            broadcastCommandStatus(command, "SIMULATED_ERROR",
                                  "指令模拟执行失败: " + e.getMessage());
            totalCommandsFailed++;
            return false;
        }
    }

    /**
     * 处理模拟电机命令
     */
    private void handleSimulatedMotorCommand(HardwareCommand command) {
        String action = command.getAction();
        Integer speed = command.getSpeed();
        Integer duration = command.getDuration();

        log.debug("模拟电机命令: action={}, speed={}, duration={}", action, speed, duration);

        // 根据动作更新模拟状态
        switch (action) {
            case "FORWARD":
                simulatedCarStatus = "MOVING_FORWARD";
                simulatedSpeed = speed != null ? speed.doubleValue() : 80.0;
                break;
            case "BACKWARD":
                simulatedCarStatus = "MOVING_BACKWARD";
                simulatedSpeed = speed != null ? -speed.doubleValue() : -60.0;
                break;
            case "LEFT":
                simulatedCarStatus = "TURNING_LEFT";
                simulatedSpeed = simulatedSpeed * 0.7; // 转向时速度降低
                break;
            case "RIGHT":
                simulatedCarStatus = "TURNING_RIGHT";
                simulatedSpeed = simulatedSpeed * 0.7; // 转向时速度降低
                break;
            case "STOP":
                simulatedCarStatus = "STOPPED";
                simulatedSpeed = 0.0;
                break;
            default:
                log.warn("未知的电机命令动作: {}", action);
                simulatedCarStatus = "IDLE";
                simulatedSpeed = 0.0;
                break;
        }

        // 如果有持续时间，安排自动停止
        if (duration != null && duration > 0 && !"STOP".equals(action)) {
            scheduleSimulatedAutoStop(duration);
        }

        // 立即生成一次传感器数据更新
        CarSensorData simulatedData = generateIntermediateSimulatedSensorData();
        broadcastSensorData(simulatedData);
    }

    /**
     * 安排模拟自动停止
     */
    private void scheduleSimulatedAutoStop(long durationMs) {
        if (scheduledExecutor != null) {
            scheduledExecutor.schedule(() -> {
                if (simulationRunning.get()) {
                    simulatedCarStatus = "STOPPED";
                    simulatedSpeed = 0.0;
                    log.debug("模拟自动停止");
                }
            }, durationMs, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * 模拟心跳响应
     */
    private void simulateHeartbeatResponse(HardwareCommand command) {
        Map<String, Object> response = new HashMap<>();
        response.put("type", "HEARTBEAT_RESPONSE");
        response.put("commandId", command.getCommandId());
        response.put("status", "ALIVE");
        response.put("mode", "SIMULATED");
        response.put("timestamp", LocalDateTime.now());

        broadcastCommandResponse(command.getCommandId(), response);
    }

    /**
     * 发送原始指令（字符串格式）
     */
    public boolean sendRawCommand(String rawCommand) {
        // 模拟模式下返回成功
        if (isSimulationMode()) {
            log.debug("模拟发送原始指令: {}", rawCommand);
            totalCommandsSent++;
            return true;
        }

        if (!isConnected.get() || hardwareSession == null) {
            log.warn("硬件未连接，无法发送原始指令");
            return false;
        }

        try {
            TextMessage message = new TextMessage(rawCommand);
            hardwareSession.sendMessage(message);
            totalCommandsSent++;
            totalBytesSent += rawCommand.length();
            log.debug("发送原始指令: {}", rawCommand);
            return true;
        } catch (IOException e) {
            log.error("发送原始指令失败: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * 紧急停止
     */
    public boolean emergencyStop() {
        log.warn("执行紧急停止");

        // 模拟模式
        if (isSimulationMode()) {
            simulatedCarStatus = "EMERGENCY_STOP";
            simulatedSpeed = 0.0;

            // 更新传感器数据
            CarSensorData simulatedData = generateIntermediateSimulatedSensorData();
            broadcastSensorData(simulatedData);

            log.info("模拟紧急停止完成");
            return true;
        }

        // 真实硬件模式
        HardwareCommand emergencyCommand = HardwareCommand.createEmergencyStopCommand();
        boolean result = sendCommand(emergencyCommand);

        if (result) {
            // 更新最后传感器数据的状态
            lastSensorData.setCarStatus("EMERGENCY_STOP");
            lastSensorData.setSpeed(0.0);
            lastSensorData.setLeftMotorSpeed(0);
            lastSensorData.setRightMotorSpeed(0);
            lastSensorData.setTimestamp(LocalDateTime.now());

            // 广播状态更新
            broadcastSensorData(lastSensorData);
        }

        return result;
    }

    /**
     * 获取最后的传感器数据
     */
    public CarSensorData getLastSensorData() {
        if (lastSensorData == null) {
            return CarSensorData.createDefault();
        }
        return lastSensorData;
    }

    /**
     * 获取传感器数据历史（简单实现）
     */
    public Map<String, CarSensorData> getSensorHistory(int count) {
        // 这里简单返回一个包含当前数据的Map
        Map<String, CarSensorData> history = new HashMap<>();
        history.put("latest", lastSensorData != null ? lastSensorData : CarSensorData.createDefault());
        return history;
    }

    /**
     * 获取硬件连接状态
     */
    public boolean isConnected() {
        // 模拟模式下返回true（表示"已连接"到模拟硬件）
        if (isSimulationMode()) {
            return true;
        }
        return isConnected.get();
    }

    /**
     * 获取硬件信息（模拟或真实）
     */
    public Map<String, Object> getHardwareInfo() {
        Map<String, Object> info = new HashMap<>();

        if (isSimulationMode()) {
            // 模拟模式下的硬件信息
            info.put("mode", "SIMULATED");
            info.put("simulationLevel", simulationLevel);
            info.put("simulationRunning", simulationRunning.get());
            info.put("message", "运行在模拟模式 - 中级模拟");
            info.put("carStatus", simulatedCarStatus);
            info.put("speed", simulatedSpeed);
            info.put("frontDistance", simulatedFrontDistance);
            info.put("hardwareSimulated", Arrays.asList(
                "ESP32-S3 (模拟)",
                "TB6612FNG 电机驱动 (模拟)",
                "超声波传感器 HC-SR04 (模拟)",
                "0.96寸 OLED SSD1306 (模拟)",
                "200万摄像头 OV2640 (模拟)"
            ));
            info.put("connectionInfo", "模拟连接: " + hardwareConfig.getWebSocketUrl());
            info.put("videoStream", "模拟视频流: " + hardwareConfig.getVideoStreamUrl());
            info.put("configHost", hardwareConfig.getHost());
            info.put("configWebSocketPort", hardwareConfig.getWebsocketPort());
            info.put("configVideoPort", hardwareConfig.getVideoPort());
        } else {
            // 真实硬件信息
            info.put("mode", "REAL_HARDWARE");
            info.put("esp32Host", hardwareConfig.getHost());
            info.put("webSocketPort", hardwareConfig.getWebsocketPort());
            info.put("videoPort", hardwareConfig.getVideoPort());
            info.put("webSocketUrl", hardwareConfig.getWebSocketUrl());
            info.put("videoStreamUrl", hardwareConfig.getVideoStreamUrl());
            info.put("connected", isConnected.get());
            info.put("connectionAttempts", connectionAttempts.get());
        }

        info.put("timestamp", LocalDateTime.now());
        info.put("configSummary", hardwareConfig.getSummary());
        return info;
    }

    /**
     * 获取连接统计信息
     */
    public Map<String, Object> getConnectionStats() {
        Map<String, Object> stats = new HashMap<>();

        if (isSimulationMode()) {
            // 模拟模式下的统计信息
            stats.put("mode", "SIMULATED");
            stats.put("simulationLevel", simulationLevel);
            stats.put("connected", true);
            stats.put("connectionAttempts", 0);
            stats.put("lastConnectionTime", LocalDateTime.now());
            stats.put("totalCommandsSent", totalCommandsSent);
            stats.put("totalCommandsFailed", totalCommandsFailed);
            stats.put("simulationRunning", simulationRunning.get());
            stats.put("simulatedCarStatus", simulatedCarStatus);
            stats.put("simulatedSpeed", simulatedSpeed);
            stats.put("lastSensorUpdateTime", lastSensorUpdateTime);
            stats.put("message", "运行在模拟模式（中级模拟）");
        } else {
            // 真实硬件连接模式下的统计信息
            stats.put("mode", "REAL_HARDWARE");
            stats.put("isConnected", isConnected.get());
            stats.put("connectionAttempts", connectionAttempts.get());
            stats.put("lastConnectionTime", lastConnectionTime);
            stats.put("totalCommandsSent", totalCommandsSent);
            stats.put("totalCommandsFailed", totalCommandsFailed);
            stats.put("totalBytesReceived", totalBytesReceived);
            stats.put("totalBytesSent", totalBytesSent);
            stats.put("pendingCommands", pendingCommands.size());
            stats.put("lastSensorUpdateTime", lastSensorUpdateTime);
        }

        stats.put("hardwareConfig", hardwareConfig.getSummary());
        stats.put("timestamp", LocalDateTime.now());
        return stats;
    }

    /**
     * 更新硬件配置
     */
    public void updateHardwareConfig(HardwareConfig newConfig) {
        log.info("更新硬件配置: {}", newConfig.getSummary());

        // 这里可以添加配置验证逻辑
        if (newConfig.isValid()) {
            // 实际应用中，这里应该更新配置并重新连接
            log.warn("配置更新功能待实现");
        } else {
            throw new IllegalArgumentException("无效的硬件配置");
        }
    }

    /**
     * WebSocket连接建立时的回调
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        // 模拟模式下不会进入这里
        log.info("WebSocket连接已建立: {}", session.getId());
        this.hardwareSession = session;
        this.isConnected.set(true);
        this.lastConnectionTime = LocalDateTime.now();

        // 发送连接成功消息
        broadcastConnectionStatus(true);

        // 发送欢迎消息到硬件
        sendWelcomeMessage();
    }

    /**
     * WebSocket收到消息时的回调
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // 模拟模式下不会进入这里
        String payload = message.getPayload();
        totalBytesReceived += payload.length();

        log.debug("收到硬件消息: {}", payload);

        try {
            // 尝试解析为传感器数据
            if (payload.contains("frontDistance") || payload.contains("front_distance") ||
                    payload.contains("sensor") || payload.contains("data")) {
                handleSensorData(payload);
            }
            // 尝试解析为指令确认
            else if (payload.contains("ack") || payload.contains("commandId") || payload.contains("response")) {
                handleCommandResponse(payload);
            }
            // 其他类型的消息
            else {
                handleOtherMessage(payload);
            }
        } catch (Exception e) {
            log.error("处理硬件消息失败: {}", e.getMessage(), e);
        }
    }

    /**
     * WebSocket连接关闭时的回调
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        // 模拟模式下不会进入这里
        log.info("WebSocket连接已关闭: {} - {}", session.getId(), status);
        this.hardwareSession = null;
        this.isConnected.set(false);

        // 清理待处理命令
        pendingCommands.clear();
        commandLatches.values().forEach(CountDownLatch::countDown);
        commandLatches.clear();
        commandResponses.clear();

        // 广播连接状态
        broadcastConnectionStatus(false);

        // 如果是异常关闭，尝试重连
        if (!CloseStatus.NORMAL.equals(status)) {
            log.warn("连接异常关闭，尝试重新连接");
            scheduleReconnect();
        }
    }

    /**
     * WebSocket发生错误时的回调
     */
    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        // 模拟模式下不会进入这里
        log.error("WebSocket传输错误: {}", exception.getMessage(), exception);
        broadcastConnectionStatus(false);
    }

    /**
     * 处理传感器数据
     */
    private void handleSensorData(String payload) {
        try {
            CarSensorData newData = commandParser.jsonToSensorData(payload);
            newData.setTimestamp(LocalDateTime.now());

            // 更新最后传感器数据
            this.lastSensorData = newData;
            this.lastSensorUpdateTime = LocalDateTime.now();

            // 广播传感器数据
            broadcastSensorData(newData);

            log.debug("传感器数据已更新: 前方距离={}cm, 电池电量={}%",
                    newData.getFrontDistance(), newData.getBatteryLevel());

        } catch (Exception e) {
            log.error("解析传感器数据失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 处理指令响应
     */
    private void handleCommandResponse(String payload) {
        try {
            Map<?, ?> response = objectMapper.readValue(payload, Map.class);

            if (response.containsKey("commandId")) {
                String commandId = response.get("commandId").toString();

                // 通知等待该命令的线程
                CountDownLatch latch = commandLatches.get(commandId);
                if (latch != null) {
                    commandResponses.put(commandId, response);
                    latch.countDown();
                    log.debug("收到指令 {} 的响应", commandId);
                }

                // 广播指令响应
                broadcastCommandResponse(commandId, response);
            }
        } catch (Exception e) {
            log.error("解析指令响应失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 处理其他消息
     */
    private void handleOtherMessage(String payload) {
        log.debug("收到其他类型消息: {}", payload);

        // 尝试广播原始消息
        try {
            Map<String, Object> messageMap = new HashMap<>();
            messageMap.put("type", "RAW_MESSAGE");
            messageMap.put("payload", payload);
            messageMap.put("timestamp", LocalDateTime.now());

            // 由于移除了messagingTemplate，这里暂时注释掉
            // String jsonMessage = objectMapper.writeValueAsString(messageMap);
            // messagingTemplate.convertAndSend("/topic/hardware/raw", jsonMessage);
        } catch (Exception e) {
            log.error("广播原始消息失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 发送欢迎消息
     */
    private void sendWelcomeMessage() {
        try {
            Map<String, Object> welcomeMsg = new HashMap<>();
            welcomeMsg.put("type", "WELCOME");
            welcomeMsg.put("message", "Java后端已连接");
            welcomeMsg.put("timestamp", LocalDateTime.now());
            welcomeMsg.put("version", "1.0.0");

            String welcomeJson = objectMapper.writeValueAsString(welcomeMsg);
            sendRawCommand(welcomeJson);
            log.info("已发送欢迎消息到硬件");
        } catch (Exception e) {
            log.error("发送欢迎消息失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 启动心跳线程
     */
    private void startHeartbeat() {
        if (heartbeatRunning.get()) {
            return;
        }

        heartbeatRunning.set(true);
        heartbeatThread = new Thread(() -> {
            log.info("心跳线程已启动");

            while (heartbeatRunning.get()) {
                try {
                    Thread.sleep(hardwareConfig.getHeartbeatInterval());

                    if (isConnected.get()) {
                        HardwareCommand heartbeat = HardwareCommand.createHeartbeatCommand();
                        sendCommand(heartbeat);
                        lastHeartbeatTime = LocalDateTime.now();

                        // 广播心跳状态
                        broadcastHeartbeatStatus();
                    }
                } catch (InterruptedException e) {
                    log.info("心跳线程被中断");
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("发送心跳失败: {}", e.getMessage(), e);
                }
            }

            log.info("心跳线程已停止");
        });

        heartbeatThread.setName("Hardware-Heartbeat-Thread");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }

    /**
     * 停止心跳线程
     */
    private void stopHeartbeat() {
        heartbeatRunning.set(false);
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
            try {
                heartbeatThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * 安排重新连接
     */
    private void scheduleReconnect() {
        // 模拟模式下不安排重连
        if (isSimulationMode()) {
            log.info("模拟模式，不安排重连");
            return;
        }

        if (!hardwareConfig.isEnabled()) {
            log.warn("硬件连接已禁用，不进行重连");
            return;
        }

        log.info("安排 {} 毫秒后重新连接", hardwareConfig.getReconnectInterval());

        new Thread(() -> {
            try {
                Thread.sleep(hardwareConfig.getReconnectInterval());
                if (!isConnected.get() && !isConnecting.get()) {
                    connectToHardware();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }

    /**
     * 广播连接状态（简化版）
     */
    private void broadcastConnectionStatus(boolean connected) {
        try {
            Map<String, Object> status = new HashMap<>();
            status.put("type", "CONNECTION_STATUS");
            status.put("connected", connected);
            status.put("timestamp", LocalDateTime.now());
            status.put("hardwareType", "ESP32-S3");
            status.put("mode", isSimulationMode() ? "SIMULATED" : "REAL");

            String jsonStatus = objectMapper.writeValueAsString(status);
            log.info("硬件连接状态: {}", jsonStatus);

        } catch (Exception e) {
            log.error("记录连接状态失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 广播传感器数据（简化版）
     */
    private void broadcastSensorData(CarSensorData sensorData) {
        try {
            String jsonData = commandParser.sensorDataToJson(sensorData);
            log.debug("传感器数据更新: {}", jsonData);

        } catch (Exception e) {
            log.error("记录传感器数据失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 广播指令状态（简化版）
     */
    private void broadcastCommandStatus(HardwareCommand command, String status, String message) {
        try {
            Map<String, Object> commandStatus = new HashMap<>();
            commandStatus.put("type", "COMMAND_STATUS");
            commandStatus.put("commandId", command.getCommandId());
            commandStatus.put("commandType", command.getType());
            commandStatus.put("commandAction", command.getAction());
            commandStatus.put("status", status);
            commandStatus.put("message", message);
            commandStatus.put("timestamp", LocalDateTime.now());
            commandStatus.put("mode", isSimulationMode() ? "SIMULATED" : "REAL");

            String jsonStatus = objectMapper.writeValueAsString(commandStatus);
            log.debug("指令状态: {}", jsonStatus);

        } catch (Exception e) {
            log.error("记录指令状态失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 广播指令响应（简化版）
     */
    private void broadcastCommandResponse(String commandId, Map<?, ?> response) {
        try {
            Map<String, Object> broadcastResponse = new HashMap<>();
            broadcastResponse.put("type", "COMMAND_RESPONSE");
            broadcastResponse.put("commandId", commandId);
            broadcastResponse.put("response", response);
            broadcastResponse.put("timestamp", LocalDateTime.now());

            String jsonResponse = objectMapper.writeValueAsString(broadcastResponse);
            log.debug("指令响应: {}", jsonResponse);

        } catch (Exception e) {
            log.error("记录指令响应失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 广播心跳状态（简化版）
     */
    private void broadcastHeartbeatStatus() {
        try {
            Map<String, Object> heartbeat = new HashMap<>();
            heartbeat.put("type", "HEARTBEAT_STATUS");
            heartbeat.put("lastHeartbeatTime", lastHeartbeatTime);
            heartbeat.put("timestamp", LocalDateTime.now());
            heartbeat.put("mode", isSimulationMode() ? "SIMULATED" : "REAL");

            String jsonHeartbeat = objectMapper.writeValueAsString(heartbeat);
            log.debug("心跳状态: {}", jsonHeartbeat);

        } catch (Exception e) {
            log.error("记录心跳状态失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 定时清理过期的待处理命令
     */
    @Scheduled(fixedDelay = 30000) // 每30秒执行一次
    public void cleanupExpiredCommands() {
        // 模拟模式下不清理
        if (isSimulationMode()) {
            return;
        }

        long now = System.currentTimeMillis();
        long timeout = hardwareConfig.getCommandTimeout();

        pendingCommands.entrySet().removeIf(entry -> {
            String commandId = entry.getKey();
            HardwareCommand command = entry.getValue();

            if (command.getTimestamp() != null) {
                long commandTime = command.getTimestamp().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
                if (now - commandTime > timeout) {
                    log.debug("清理过期命令: {}", commandId);

                    // 通知等待的线程
                    CountDownLatch latch = commandLatches.get(commandId);
                    if (latch != null) {
                        latch.countDown();
                        commandLatches.remove(commandId);
                    }

                    commandResponses.remove(commandId);
                    broadcastCommandStatus(command, "EXPIRED", "命令已过期");
                    return true;
                }
            }
            return false;
        });
    }

    /**
     * 定时检查连接状态
     */
    @Scheduled(fixedRate = 10000) // 每10秒执行一次
    public void checkConnectionStatus() {
        // 模拟模式下不检查硬件连接
        if (isSimulationMode()) {
            return;
        }

        if (hardwareConfig.isEnabled() && !isConnected.get() && !isConnecting.get()) {
            log.info("检测到连接断开，尝试重新连接");
            scheduleReconnect();
        }
    }
}