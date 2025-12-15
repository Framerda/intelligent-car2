package com.intelligentcar.service;

import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import com.intelligentcar.model.CarStatus;
import com.intelligentcar.websocket.CarCommandHandler;
import com.intelligentcar.model.ControlCommand;
import com.intelligentcar.model.HardwareCommand;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

@Service
public class CarControlService {

    private CarStatus currentStatus;
    private Map<String, WebSocketSession> controlSessions = new ConcurrentHashMap<>();
    private boolean isConnected = false;
    private LocalDateTime lastConnectionTime;

    // 新增：注入CarHardwareService
    private final CarHardwareService carHardwareService;

    public CarControlService(CarHardwareService carHardwareService) {
        // 初始化小车状态
        this.currentStatus = new CarStatus();
        this.currentStatus.setSpeed(0);
        this.currentStatus.setDirection("STOP");
        this.currentStatus.setFrontDistance(0);
        this.currentStatus.setLeftDistance(0);
        this.currentStatus.setRightDistance(0);
        this.currentStatus.setBatteryLevel(100);
        this.currentStatus.setTimestamp(LocalDateTime.now());

        // 注入硬件服务
        this.carHardwareService = carHardwareService;
    }

    /**
     * 注册控制会话
     */
    public void registerControlSession(String sessionId, WebSocketSession session) {
        controlSessions.put(sessionId, session);
        isConnected = true;
        lastConnectionTime = LocalDateTime.now();
    }

    /**
     * 移除控制会话
     */
    public void removeControlSession(String sessionId) {
        controlSessions.remove(sessionId);
        if (controlSessions.isEmpty()) {
            isConnected = false;
        }
    }

    /**
     * 执行控制命令
     */
    public void executeCommand(String command, String value) {
        ControlCommand controlCommand = new ControlCommand();
        controlCommand.setCommand(command);
        controlCommand.setValue(value);

        // 更新小车状态
        updateCarStatus(controlCommand);

        // =============== 新增：发送指令到硬件 ===============
        HardwareCommand hardwareCommand = convertToHardwareCommand(controlCommand);
        if (hardwareCommand != null) {
            boolean hardwareResult = carHardwareService.sendCommand(hardwareCommand);

            if (!hardwareResult) {
                System.err.println("警告：发送指令到硬件失败: " + command);
            }
        }

        // 通过WebSocket发送给所有连接的客户端
        sendCommandToAll(controlCommand);
    }

    /**
     * 紧急停止
     */
    public void emergencyStop() {
        ControlCommand emergencyCommand = new ControlCommand();
        emergencyCommand.setCommand("EMERGENCY_STOP");

        // 更新状态
        currentStatus.setSpeed(0);
        currentStatus.setDirection("STOP");

        // =============== 新增：发送紧急停止指令到硬件 ===============
        HardwareCommand hardwareEmergencyCommand = HardwareCommand.createEmergencyStopCommand();
        boolean hardwareResult = carHardwareService.sendCommand(hardwareEmergencyCommand);

        if (!hardwareResult) {
            System.err.println("警告：发送紧急停止指令到硬件失败");
        }

        // 发送紧急停止命令给前端
        sendCommandToAll(emergencyCommand);
    }

    /**
     * 更新小车状态
     */
    private void updateCarStatus(ControlCommand command) {
        switch (command.getCommand().toUpperCase()) {
            case "FORWARD":
                currentStatus.setDirection("FORWARD");
                currentStatus.setSpeed(50); // 默认速度值
                break;
            case "BACKWARD":
                currentStatus.setDirection("BACKWARD");
                currentStatus.setSpeed(30);
                break;
            case "LEFT":
                currentStatus.setDirection("LEFT");
                break;
            case "RIGHT":
                currentStatus.setDirection("RIGHT");
                break;
            case "STOP":
                currentStatus.setDirection("STOP");
                currentStatus.setSpeed(0);
                break;
            case "SPEED":
                if (command.getValue() != null) {
                    try {
                        int speedValue = Integer.parseInt(command.getValue());
                        currentStatus.setSpeed(speedValue);

                        // =============== 新增：发送速度指令到硬件 ===============
                        HardwareCommand speedCommand = HardwareCommand.createSpeedCommand(speedValue);
                        carHardwareService.sendCommand(speedCommand);
                    } catch (NumberFormatException e) {
                        System.err.println("速度值格式错误: " + command.getValue());
                    }
                }
                break;
            // =============== 新增：摄像头控制 ===============
            case "CAMERA":
                if (command.getValue() != null) {
                    HardwareCommand cameraCommand = HardwareCommand.createCameraCommand(command.getValue());
                    carHardwareService.sendCommand(cameraCommand);
                }
                break;
        }
        currentStatus.setTimestamp(LocalDateTime.now());
    }

    /**
     * 将ControlCommand转换为HardwareCommand
     */
    private HardwareCommand convertToHardwareCommand(ControlCommand controlCommand) {
        String commandType = controlCommand.getCommand().toUpperCase();
        String value = controlCommand.getValue();

        switch (commandType) {
            case "FORWARD":
                // 前进时左右电机速度相同
                return HardwareCommand.createMotorCommand("FORWARD", 150, 150);

            case "BACKWARD":
                // 后退时左右电机速度相同
                return HardwareCommand.createMotorCommand("BACKWARD", 150, 150);

            case "LEFT":
                // 左转：右电机快，左电机慢或反向
                return HardwareCommand.createMotorCommand("TURN_LEFT", 100, 200);

            case "RIGHT":
                // 右转：左电机快，右电机慢或反向
                return HardwareCommand.createMotorCommand("TURN_RIGHT", 200, 100);

            case "STOP":
                return HardwareCommand.createMotorCommand("STOP", 0, 0);

            case "SPEED":
                if (value != null) {
                    try {
                        int speed = Integer.parseInt(value);
                        // 设置左右电机速度
                        return HardwareCommand.builder()
                                .type("MOTOR_CONTROL")
                                .action("SET_SPEED")
                                .leftSpeed(speed)
                                .rightSpeed(speed)
                                .commandId("SPEED_" + System.currentTimeMillis())
                                .timestamp(LocalDateTime.now())
                                .build();
                    } catch (NumberFormatException e) {
                        System.err.println("速度值格式错误: " + value);
                    }
                }
                return null;

            case "EMERGENCY_STOP":
                return HardwareCommand.createEmergencyStopCommand();

            default:
                // 其他指令类型
                return HardwareCommand.builder()
                        .type("CUSTOM")
                        .action(commandType)
                        .value(value != null ? Integer.parseInt(value) : null)
                        .commandId("CMD_" + System.currentTimeMillis())
                        .timestamp(LocalDateTime.now())
                        .build();
        }
    }

    /**
     * 发送命令给所有连接
     */
    private void sendCommandToAll(ControlCommand command) {
        TextMessage message = new TextMessage(command.toJson());
        for (WebSocketSession session : controlSessions.values()) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(message);
                } catch (IOException e) {
                    System.err.println("发送命令失败: " + e.getMessage());
                }
            }
        }
    }

    /**
     * 获取当前状态
     */
    public CarStatus getCurrentStatus() {
        // =============== 新增：从硬件服务获取最新传感器数据 ===============
        if (carHardwareService != null) {
            com.intelligentcar.model.CarSensorData sensorData = carHardwareService.getLastSensorData();
            if (sensorData != null) {
                // 更新传感器数据到CarStatus
                currentStatus.setFrontDistance(sensorData.getFrontDistance().intValue());
                currentStatus.setLeftDistance(sensorData.getLeftDistance().intValue());
                currentStatus.setRightDistance(sensorData.getRightDistance().intValue());
                currentStatus.setBatteryLevel(sensorData.getBatteryLevel().intValue());
                currentStatus.setSpeed(sensorData.getSpeed().intValue());
                currentStatus.setTimestamp(sensorData.getTimestamp());
            }
        }

        return currentStatus;
    }

    /**
     * 更新传感器数据
     */
    public void updateSensorData(int frontDistance, int leftDistance, int rightDistance) {
        currentStatus.setFrontDistance(frontDistance);
        currentStatus.setLeftDistance(leftDistance);
        currentStatus.setRightDistance(rightDistance);
        currentStatus.setTimestamp(LocalDateTime.now());
    }

    /**
     * =============== 新增：从硬件服务更新传感器数据 ===============
     */
    public void updateSensorDataFromHardware(com.intelligentcar.model.CarSensorData sensorData) {
        if (sensorData != null) {
            currentStatus.setFrontDistance(sensorData.getFrontDistance().intValue());
            currentStatus.setLeftDistance(sensorData.getLeftDistance().intValue());
            currentStatus.setRightDistance(sensorData.getRightDistance().intValue());
            currentStatus.setBatteryLevel(sensorData.getBatteryLevel().intValue());
            currentStatus.setSpeed(sensorData.getSpeed().intValue());

            // 更新方向状态
            if (sensorData.getCarStatus() != null) {
                currentStatus.setDirection(sensorData.getCarStatus());
            }

            currentStatus.setTimestamp(sensorData.getTimestamp());
        }
    }

    /**
     * 检查连接状态
     */
    public boolean isConnected() {
        // =============== 修改：同时检查前端连接和硬件连接 ===============
        boolean hardwareConnected = carHardwareService != null && carHardwareService.isConnected();
        return isConnected || hardwareConnected;
    }

    /**
     * =============== 新增：获取硬件连接状态 ===============
     */
    public boolean isHardwareConnected() {
        return carHardwareService != null && carHardwareService.isConnected();
    }

    /**
     * =============== 新增：获取前端连接状态 ===============
     */
    public boolean isWebSocketConnected() {
        return isConnected;
    }

    /**
     * 获取活动连接数
     */
    public int getActiveConnections() {
        return controlSessions.size();
    }

    /**
     * =============== 新增：获取硬件服务 ===============
     */
    public CarHardwareService getCarHardwareService() {
        return carHardwareService;
    }
}