package com.intelligentcar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class IntelligentCarApplication implements ApplicationListener<WebServerInitializedEvent> {

    private static int actualPort = 0;
    private static ConfigurableApplicationContext context;

    public static void main(String[] args) {
        // 设置系统属性确保UTF-8编码
        System.setProperty("file.encoding", "UTF-8");
        System.setProperty("sun.jnu.encoding", "UTF-8");

        System.out.println("==============================================");
        System.out.println("  智能小车Web控制平台正在启动...");
        System.out.println("  版本: 1.0.0");
        System.out.println("  开发者: 智能小车项目组");
        System.out.println("  启动时间: " + java.time.LocalDateTime.now());
        System.out.println("==============================================");

        context = SpringApplication.run(IntelligentCarApplication.class, args);
    }

    @Override
    public void onApplicationEvent(WebServerInitializedEvent event) {
        // 获取实际分配的端口
        actualPort = event.getWebServer().getPort();

        // 延迟打印，确保所有组件初始化完成
        new Thread(() -> {
            try {
                Thread.sleep(2000); // 等待2秒
                printStartupInfo();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }

    private void printStartupInfo() {
        System.out.println("\n==============================================");
        System.out.println("  智能小车Web控制平台启动成功！");
        System.out.println("  访问地址: http://localhost:" + actualPort);
        System.out.println("  控制页面: http://localhost:" + actualPort + "/index.html");
        System.out.println("  WebSocket地址: ws://localhost:" + actualPort + "/websocket");
        System.out.println("  当前模式: 模拟模式");
        System.out.println("==============================================\n");

        // 打印模拟模式说明
        System.out.println("模拟模式说明：");
        System.out.println("- 当前运行在模拟模式，无需真实硬件");
        System.out.println("- 传感器数据会自动生成并更新");
        System.out.println("- 可以正常使用前端控制界面");
        System.out.println("- 如需连接真实硬件，请修改配置并重启");
        System.out.println("==============================================\n");
    }

    /**
     * 获取实际端口（静态方法，其他类可以调用）
     */
    public static int getActualPort() {
        return actualPort;
    }

    /**
     * 获取实际访问地址（静态方法，其他类可以调用）
     */
    public static String getBaseUrl() {
        return "http://localhost:" + actualPort;
    }

    /**
     * 获取WebSocket地址（静态方法，其他类可以调用）
     */
    public static String getWebSocketUrl() {
        return "ws://localhost:" + actualPort + "/websocket";
    }
}