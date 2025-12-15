// src/main/java/com/intelligentcar/config/WebSocketConfig.java
package com.intelligentcar.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

import com.intelligentcar.websocket.CarCommandHandler;
import com.intelligentcar.websocket.CarStatusHandler;
import com.intelligentcar.websocket.VideoStreamHandler;
import com.intelligentcar.websocket.HardwareStatusHandler;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    // 注入CarControlService
    @Autowired
    private com.intelligentcar.service.CarControlService carControlService;

    // 注入VideoStreamHandler
    @Autowired
    private VideoStreamHandler videoStreamHandler;

    // 注入HardwareStatusHandler
    @Autowired
    private HardwareStatusHandler hardwareStatusHandler;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // 小车控制WebSocket - 用于前端发送控制指令
        registry.addHandler(carCommandHandler(), "/ws/control")
                .addInterceptors(new HttpSessionHandshakeInterceptor())
                .setAllowedOriginPatterns("*");

        // 小车状态WebSocket - 用于前端订阅状态更新
        registry.addHandler(carStatusHandler(), "/ws/status")
                .addInterceptors(new HttpSessionHandshakeInterceptor())
                .setAllowedOriginPatterns("*");

        // 视频流WebSocket - 用于传输视频帧数据
        registry.addHandler(videoStreamHandler, "/ws/video")
                .addInterceptors(new HttpSessionHandshakeInterceptor())
                .setAllowedOriginPatterns("*");

        // 硬件状态WebSocket - 用于硬件连接状态、传感器数据监控
        registry.addHandler(hardwareStatusHandler, "/ws/hardware")
                .addInterceptors(new HttpSessionHandshakeInterceptor())
                .setAllowedOriginPatterns("*");
    }

    // 声明CarCommandHandler为Bean
    @Bean
    public CarCommandHandler carCommandHandler() {
        return new CarCommandHandler(carControlService);
    }

    // 声明CarStatusHandler为Bean
    @Bean
    public CarStatusHandler carStatusHandler() {
        return new CarStatusHandler(carControlService);
    }

    // WebSocket配置Bean - 设置缓冲区大小
    @Bean
    public ServletServerContainerFactoryBean createWebSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();

        // 设置文本消息缓冲区大小（字节）
        container.setMaxTextMessageBufferSize(8192 * 10); // 80KB

        // 设置二进制消息缓冲区大小（字节）
        container.setMaxBinaryMessageBufferSize(8192 * 100); // 800KB，用于可能的视频流

        // 设置空闲超时时间（毫秒）
        container.setMaxSessionIdleTimeout(30 * 60 * 1000L); // 30分钟

        // 设置异步发送超时时间（毫秒）
        container.setAsyncSendTimeout(10000L); // 10秒

        return container;
    }
}