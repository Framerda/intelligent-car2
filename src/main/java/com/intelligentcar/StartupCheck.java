package com.intelligentcar;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.LocalDateTime;

@Component
public class StartupCheck implements ApplicationListener<ApplicationReadyEvent> {

    @Autowired
    private Environment environment;

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        System.out.println("执行启动检查...");

        // 检查必要目录
        checkDirectories();

        // 检查系统配置
        checkConfiguration();

        // 检查应用状态
        checkApplicationStatus();

        System.out.println("启动检查完成！");
    }

    private void checkDirectories() {
        String[] directories = {
            "recordings",
            "logs",
            "uploads",
            "static"
        };

        for (String dir : directories) {
            File directory = new File(dir);
            if (!directory.exists()) {
                if (directory.mkdirs()) {
                    System.out.println("✓ 创建目录: " + directory.getAbsolutePath());
                } else {
                    System.out.println("✗ 无法创建目录: " + directory.getAbsolutePath());
                }
            } else {
                System.out.println("✓ 目录存在: " + directory.getAbsolutePath());
            }
        }
    }

    private void checkConfiguration() {
        System.out.println("\n检查系统配置:");

        // Java版本
        System.out.println("• Java版本: " + System.getProperty("java.version"));

        // 操作系统
        System.out.println("• 操作系统: " + System.getProperty("os.name") + " " + System.getProperty("os.version"));

        // 内存信息
        Runtime runtime = Runtime.getRuntime();
        long maxMemory = runtime.maxMemory() / (1024 * 1024);
        long totalMemory = runtime.totalMemory() / (1024 * 1024);
        long freeMemory = runtime.freeMemory() / (1024 * 1024);
        double memoryUsage = (double) (totalMemory - freeMemory) / totalMemory * 100;

        System.out.println("• 最大内存: " + maxMemory + "MB");
        System.out.println("• 已分配内存: " + totalMemory + "MB");
        System.out.println("• 可用内存: " + freeMemory + "MB");
        System.out.println(String.format("• 内存使用率: %.2f%%", memoryUsage));

        // CPU信息
        int processors = runtime.availableProcessors();
        System.out.println("• CPU核心数: " + processors);

        // 应用端口
        String port = environment.getProperty("server.port", "8080");
        System.out.println("• 应用端口: " + port);

        // 硬件配置
        String hardwareEnabled = environment.getProperty("car.hardware.enabled", "false");
        String simulated = environment.getProperty("car.hardware.simulated", "false");
        System.out.println("• 硬件连接: " + (Boolean.parseBoolean(hardwareEnabled) ? "已启用" : "已禁用"));
        System.out.println("• 模拟模式: " + (Boolean.parseBoolean(simulated) ? "已启用" : "已禁用"));
    }

    private void checkApplicationStatus() {
        System.out.println("\n应用状态检查:");
        System.out.println("• 启动时间: " + LocalDateTime.now());
        System.out.println("• Spring Boot版本: " + getSpringBootVersion());
        System.out.println("• 应用名称: " + environment.getProperty("spring.application.name", "unknown"));
        System.out.println("• 上下文路径: " + environment.getProperty("server.servlet.context-path", "/"));
        System.out.println("✓ 应用状态正常");
    }

    private String getSpringBootVersion() {
        try {
            Package springBootPackage = org.springframework.boot.SpringApplication.class.getPackage();
            return springBootPackage.getImplementationVersion();
        } catch (Exception e) {
            return "unknown";
        }
    }
}