package com.intelligentcar.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.intelligentcar.model.HardwareCommand;
import com.intelligentcar.model.CarSensorData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 指令解析工具类
 * 负责解析和构建与ESP32-S3通信的协议
 */
@Slf4j
@Component
public class CommandParser {

    private final ObjectMapper objectMapper;

    public CommandParser() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }

    /**
     * 将硬件指令转换为JSON字符串
     */
    public String commandToJson(HardwareCommand command) {
        try {
            return objectMapper.writeValueAsString(command);
        } catch (JsonProcessingException e) {
            log.error("序列化硬件指令失败: {}", e.getMessage(), e);
            return createSimpleCommandJson(command);
        }
    }

    /**
     * 创建简单的指令JSON（备用方法）
     */
    private String createSimpleCommandJson(HardwareCommand command) {
        Map<String, Object> simpleCommand = new HashMap<>();
        simpleCommand.put("type", command.getType());
        simpleCommand.put("action", command.getAction());

        if (command.getValue() != null) {
            simpleCommand.put("value", command.getValue());
        }

        if (command.getLeftSpeed() != null) {
            simpleCommand.put("leftSpeed", command.getLeftSpeed());
        }

        if (command.getRightSpeed() != null) {
            simpleCommand.put("rightSpeed", command.getRightSpeed());
        }

        if (command.getDuration() != null) {
            simpleCommand.put("duration", command.getDuration());
        }

        simpleCommand.put("priority", command.getPriority());
        simpleCommand.put("requireAck", command.getRequireAck());
        simpleCommand.put("commandId", command.getCommandId());
        simpleCommand.put("timestamp", LocalDateTime.now().toString());

        try {
            return objectMapper.writeValueAsString(simpleCommand);
        } catch (JsonProcessingException e) {
            return "{\"type\":\"" + command.getType() +
                    "\",\"action\":\"" + command.getAction() +
                    "\",\"timestamp\":\"" + LocalDateTime.now() + "\"}";
        }
    }

    /**
     * 将JSON字符串解析为硬件指令
     */
    public HardwareCommand jsonToCommand(String json) {
        try {
            return objectMapper.readValue(json, HardwareCommand.class);
        } catch (JsonProcessingException e) {
            log.error("解析硬件指令失败: {}", e.getMessage(), e);
            return parseSimpleCommandJson(json);
        }
    }

    /**
     * 解析简单的指令JSON（备用方法）
     */
    private HardwareCommand parseSimpleCommandJson(String json) {
        try {
            Map<?, ?> map = objectMapper.readValue(json, Map.class);
            HardwareCommand command = new HardwareCommand();

            if (map.containsKey("type")) {
                command.setType(map.get("type").toString());
            }

            if (map.containsKey("action")) {
                command.setAction(map.get("action").toString());
            }

            if (map.containsKey("value")) {
                command.setValue(Integer.parseInt(map.get("value").toString()));
            }

            if (map.containsKey("leftSpeed")) {
                command.setLeftSpeed(Integer.parseInt(map.get("leftSpeed").toString()));
            }

            if (map.containsKey("rightSpeed")) {
                command.setRightSpeed(Integer.parseInt(map.get("rightSpeed").toString()));
            }

            if (map.containsKey("duration")) {
                command.setDuration(Integer.parseInt(map.get("duration").toString()));
            }

            if (map.containsKey("priority")) {
                command.setPriority(Integer.parseInt(map.get("priority").toString()));
            }

            if (map.containsKey("requireAck")) {
                command.setRequireAck(Boolean.parseBoolean(map.get("requireAck").toString()));
            }

            if (map.containsKey("commandId")) {
                command.setCommandId(map.get("commandId").toString());
            } else {
                command.setCommandId("CMD_" + System.currentTimeMillis() + "_" + (int)(Math.random() * 1000));
            }

            command.setTimestamp(LocalDateTime.now());

            return command;
        } catch (Exception e) {
            log.error("解析简单指令JSON失败: {}", e.getMessage(), e);
            return HardwareCommand.builder()
                    .type("UNKNOWN")
                    .action("PARSE_ERROR")
                    .commandId("ERROR_" + System.currentTimeMillis())
                    .timestamp(LocalDateTime.now())
                    .build();
        }
    }

    /**
     * 将JSON字符串解析为传感器数据
     */
    public CarSensorData jsonToSensorData(String json) {
        try {
            return objectMapper.readValue(json, CarSensorData.class);
        } catch (JsonProcessingException e) {
            log.error("解析传感器数据失败: {}", e.getMessage(), e);
            return parseSimpleSensorDataJson(json);
        }
    }

    /**
     * 解析简单的传感器数据JSON（备用方法）
     */
    private CarSensorData parseSimpleSensorDataJson(String json) {
        try {
            Map<?, ?> map = objectMapper.readValue(json, Map.class);
            CarSensorData sensorData = CarSensorData.createDefault();

            // 更新传感器数据
            if (map.containsKey("front_distance") || map.containsKey("frontDistance")) {
                String key = map.containsKey("front_distance") ? "front_distance" : "frontDistance";
                sensorData.setFrontDistance(Double.parseDouble(map.get(key).toString()));
            }

            if (map.containsKey("left_distance") || map.containsKey("leftDistance")) {
                String key = map.containsKey("left_distance") ? "left_distance" : "leftDistance";
                sensorData.setLeftDistance(Double.parseDouble(map.get(key).toString()));
            }

            if (map.containsKey("right_distance") || map.containsKey("rightDistance")) {
                String key = map.containsKey("right_distance") ? "right_distance" : "rightDistance";
                sensorData.setRightDistance(Double.parseDouble(map.get(key).toString()));
            }

            if (map.containsKey("battery_level") || map.containsKey("batteryLevel")) {
                String key = map.containsKey("battery_level") ? "battery_level" : "batteryLevel";
                sensorData.setBatteryLevel(Double.parseDouble(map.get(key).toString()));
            }

            if (map.containsKey("speed")) {
                sensorData.setSpeed(Double.parseDouble(map.get("speed").toString()));
            }

            if (map.containsKey("temperature")) {
                sensorData.setTemperature(Double.parseDouble(map.get("temperature").toString()));
            }

            if (map.containsKey("car_status") || map.containsKey("carStatus")) {
                String key = map.containsKey("car_status") ? "car_status" : "carStatus";
                sensorData.setCarStatus(map.get(key).toString());
            }

            sensorData.setTimestamp(LocalDateTime.now());
            sensorData.setSource("ESP32-S3");

            return sensorData;
        } catch (Exception e) {
            log.error("解析简单传感器数据JSON失败: {}", e.getMessage(), e);
            return CarSensorData.createDefault();
        }
    }

    /**
     * 将传感器数据转换为JSON字符串
     */
    public String sensorDataToJson(CarSensorData sensorData) {
        try {
            return objectMapper.writeValueAsString(sensorData);
        } catch (JsonProcessingException e) {
            log.error("序列化传感器数据失败: {}", e.getMessage(), e);
            return createSimpleSensorDataJson(sensorData);
        }
    }

    /**
     * 创建简单的传感器数据JSON（备用方法）
     */
    private String createSimpleSensorDataJson(CarSensorData sensorData) {
        Map<String, Object> simpleData = new HashMap<>();
        simpleData.put("frontDistance", sensorData.getFrontDistance());
        simpleData.put("leftDistance", sensorData.getLeftDistance());
        simpleData.put("rightDistance", sensorData.getRightDistance());
        simpleData.put("batteryLevel", sensorData.getBatteryLevel());
        simpleData.put("speed", sensorData.getSpeed());
        simpleData.put("temperature", sensorData.getTemperature());
        simpleData.put("carStatus", sensorData.getCarStatus());
        simpleData.put("timestamp", LocalDateTime.now().toString());
        simpleData.put("source", "ESP32-S3");

        try {
            return objectMapper.writeValueAsString(simpleData);
        } catch (JsonProcessingException e) {
            return "{\"frontDistance\":" + sensorData.getFrontDistance() +
                    ",\"timestamp\":\"" + LocalDateTime.now() + "\"}";
        }
    }

    /**
     * 创建ESP32-S3原始指令格式
     * 用于直接发送给ESP32-S3的原始协议
     */
    public String createEsp32RawCommand(String type, String action, Map<String, Object> params) {
        Map<String, Object> rawCommand = new HashMap<>();
        rawCommand.put("cmd", type);
        rawCommand.put("action", action);
        rawCommand.put("params", params);
        rawCommand.put("ts", System.currentTimeMillis());
        rawCommand.put("id", "RAW_" + System.currentTimeMillis());

        try {
            return objectMapper.writeValueAsString(rawCommand);
        } catch (JsonProcessingException e) {
            log.error("创建原始指令失败: {}", e.getMessage(), e);
            return "{\"cmd\":\"" + type + "\",\"action\":\"" + action + "\",\"ts\":" + System.currentTimeMillis() + "}";
        }
    }

    /**
     * 解析ESP32-S3原始响应
     */
    public Map<String, Object> parseEsp32RawResponse(String response) {
        try {
            return objectMapper.readValue(response, Map.class);
        } catch (Exception e) {
            log.error("解析原始响应失败: {}", e.getMessage(), e);
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("status", "ERROR");
            errorResponse.put("message", "解析失败: " + e.getMessage());
            return errorResponse;
        }
    }

    /**
     * 验证指令格式是否正确
     */
    public boolean validateCommand(String json) {
        try {
            Map<?, ?> map = objectMapper.readValue(json, Map.class);
            return map.containsKey("type") && map.containsKey("action");
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 验证传感器数据格式是否正确
     */
    public boolean validateSensorData(String json) {
        try {
            Map<?, ?> map = objectMapper.readValue(json, Map.class);
            return map.containsKey("timestamp") &&
                    (map.containsKey("frontDistance") || map.containsKey("front_distance"));
        } catch (Exception e) {
            return false;
        }
    }
}