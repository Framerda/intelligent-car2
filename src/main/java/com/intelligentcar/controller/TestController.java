// src/main/java/com/intelligentcar/controller/TestController.java
package com.intelligentcar.controller;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/test")
public class TestController {

    @GetMapping("/status")
    public Map<String, Object> getStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("status", "OK");
        status.put("message", "智能小车控制平台运行正常");
        status.put("timestamp", LocalDateTime.now());
        status.put("mode", "SIMULATION");
        return status;
    }

    @GetMapping("/sensors")
    public Map<String, Object> getSensors() {
        Map<String, Object> sensors = new HashMap<>();
        sensors.put("frontDistance", 50 + Math.random() * 100);
        sensors.put("leftDistance", 30 + Math.random() * 80);
        sensors.put("rightDistance", 30 + Math.random() * 80);
        sensors.put("batteryLevel", 60 + Math.random() * 40);
        sensors.put("speed", Math.random() * 100);
        sensors.put("temperature", 20 + Math.random() * 15);
        sensors.put("carStatus", "IDLE");
        sensors.put("timestamp", LocalDateTime.now());
        return sensors;
    }

    @PostMapping("/control/{command}")
    public Map<String, Object> controlCar(@PathVariable String command, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> response = new HashMap<>();
        response.put("status", "SUCCESS");
        response.put("command", command);
        response.put("message", "指令执行成功 (模拟模式)");
        response.put("value", body != null ? body.get("value") : null);
        response.put("timestamp", LocalDateTime.now());
        return response;
    }
}