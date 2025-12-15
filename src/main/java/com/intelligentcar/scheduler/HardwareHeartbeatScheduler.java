package com.intelligentcar.scheduler;

import com.intelligentcar.config.HardwareConfig;
import com.intelligentcar.model.HardwareCommand;
import com.intelligentcar.service.CarHardwareService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 硬件心跳调度器
 * 负责定期发送心跳信号给硬件，并监控硬件连接状态
 */
@Slf4j
@Component
public class HardwareHeartbeatScheduler {

    private final CarHardwareService carHardwareService;
    private final HardwareConfig hardwareConfig;

    // 心跳统计
    private final AtomicInteger heartbeatCount = new AtomicInteger(0);
    private final AtomicInteger missedHeartbeats = new AtomicInteger(0);
    private LocalDateTime lastSuccessfulHeartbeat;
    private LocalDateTime lastHeartbeatAttempt;

    // 连接监控
    private boolean lastConnectionState = false;
    private LocalDateTime lastConnectionChange;

    // 配置
    private static final int MAX_MISSED_HEARTBEATS = 3;
    private static final int HEARTBEAT_INTERVAL_MS = 10000; // 10秒
    private static final int CONNECTION_CHECK_INTERVAL_MS = 5000; // 5秒

    @Autowired
    public HardwareHeartbeatScheduler(CarHardwareService carHardwareService, HardwareConfig hardwareConfig) {
        this.carHardwareService = carHardwareService;
        this.hardwareConfig = hardwareConfig;
        this.lastSuccessfulHeartbeat = LocalDateTime.now();
        this.lastHeartbeatAttempt = LocalDateTime.now();
        this.lastConnectionChange = LocalDateTime.now();
    }

    /**
     * 检查是否应该执行硬件心跳（模拟模式不执行）
     */
    private boolean shouldExecuteHardwareTasks() {
        // 如果是模拟模式，不执行硬件心跳
        if (hardwareConfig.isSimulated()) {
            return false;
        }

        // 如果硬件未启用，不执行硬件心跳
        if (!hardwareConfig.isEnabled()) {
            return false;
        }

        return true;
    }

    /**
     * 心跳调度任务 - 每10秒执行一次
     */
    @Scheduled(fixedRate = HEARTBEAT_INTERVAL_MS)
    public void sendHeartbeat() {
        // 检查是否应该执行硬件任务
        if (!shouldExecuteHardwareTasks()) {
            log.debug("模拟模式或硬件已禁用，跳过心跳发送");
            return;
        }

        if (!carHardwareService.isConnected()) {
            log.debug("硬件未连接，跳过心跳发送");
            missedHeartbeats.incrementAndGet();
            return;
        }

        lastHeartbeatAttempt = LocalDateTime.now();

        try {
            // 创建心跳指令
            HardwareCommand heartbeat = HardwareCommand.createHeartbeatCommand();

            // 发送心跳
            boolean success = carHardwareService.sendCommand(heartbeat);

            if (success) {
                // 心跳成功
                heartbeatCount.incrementAndGet();
                missedHeartbeats.set(0);
                lastSuccessfulHeartbeat = LocalDateTime.now();

                log.debug("心跳 #{} 发送成功", heartbeatCount.get());

                // 记录心跳延迟
                long delay = ChronoUnit.MILLIS.between(lastHeartbeatAttempt, lastSuccessfulHeartbeat);
                if (delay > 1000) {
                    log.warn("心跳响应延迟较高: {}ms", delay);
                }

            } else {
                // 心跳失败
                int missed = missedHeartbeats.incrementAndGet();
                log.warn("心跳发送失败，连续失败次数: {}", missed);

                // 如果连续失败超过阈值，尝试重新连接
                if (missed >= MAX_MISSED_HEARTBEATS) {
                    log.error("连续心跳失败超过 {} 次，尝试重新连接硬件", MAX_MISSED_HEARTBEATS);
                    attemptReconnect();
                }
            }

        } catch (Exception e) {
            log.error("心跳发送异常: {}", e.getMessage(), e);
            missedHeartbeats.incrementAndGet();
        }
    }

    /**
     * 连接状态监控任务 - 每5秒执行一次
     */
    @Scheduled(fixedRate = CONNECTION_CHECK_INTERVAL_MS)
    public void monitorConnection() {
        // 检查是否应该执行硬件任务
        if (!shouldExecuteHardwareTasks()) {
            log.debug("模拟模式或硬件已禁用，跳过连接监控");
            return;
        }

        boolean currentState = carHardwareService.isConnected();

        // 检查连接状态是否变化
        if (currentState != lastConnectionState) {
            lastConnectionState = currentState;
            lastConnectionChange = LocalDateTime.now();

            if (currentState) {
                log.info("硬件连接已建立");
                // 连接建立时重置心跳计数器
                missedHeartbeats.set(0);
                heartbeatCount.set(0);

                // 发送欢迎消息
                sendWelcomeAfterConnection();

            } else {
                log.warn("硬件连接已断开");

                // 检查断开时间，如果超过阈值则尝试重连
                long disconnectedSeconds = ChronoUnit.SECONDS.between(lastConnectionChange, LocalDateTime.now());
                if (disconnectedSeconds > 30) {
                    log.info("连接已断开 {} 秒，尝试重新连接", disconnectedSeconds);
                    attemptReconnect();
                }
            }
        }

        // 检查心跳状态
        checkHeartbeatStatus();
    }

    /**
     * 硬件健康检查任务 - 每30秒执行一次
     */
    @Scheduled(fixedRate = 30000)
    public void healthCheck() {
        // 检查是否应该执行硬件任务
        if (!shouldExecuteHardwareTasks()) {
            log.debug("模拟模式或硬件已禁用，跳过健康检查");
            return;
        }

        if (!carHardwareService.isConnected()) {
            log.debug("硬件未连接，跳过健康检查");
            return;
        }

        log.info("执行硬件健康检查...");

        try {
            // 获取连接统计
            var stats = carHardwareService.getConnectionStats();

            // 检查关键指标
            boolean isHealthy = true;
            StringBuilder healthStatus = new StringBuilder();

            // 检查心跳
            long secondsSinceLastHeartbeat = ChronoUnit.SECONDS.between(lastSuccessfulHeartbeat, LocalDateTime.now());
            if (secondsSinceLastHeartbeat > 30) {
                isHealthy = false;
                healthStatus.append("心跳异常（最后心跳: ").append(secondsSinceLastHeartbeat).append("秒前）; ");
            }

            // 检查命令失败率
            long totalCommands = (Long) stats.getOrDefault("totalCommandsSent", 0L);
            long failedCommands = (Long) stats.getOrDefault("totalCommandsFailed", 0L);

            // 将 failureRate 变量提到外部
            double failureRate = 0.0;

            if (totalCommands > 10) {
                failureRate = (double) failedCommands / totalCommands;
                if (failureRate > 0.3) { // 失败率超过30%
                    isHealthy = false;
                    healthStatus.append(String.format("命令失败率过高: %.1f%%; ", failureRate * 100));
                }
            }

            // 检查待处理命令数量
            int pendingCommands = (Integer) stats.getOrDefault("pendingCommands", 0);
            if (pendingCommands > 5) {
                isHealthy = false;
                healthStatus.append("待处理命令过多: ").append(pendingCommands).append("个; ");
            }

            // 输出健康状态
            if (isHealthy) {
                log.info("硬件健康检查通过: {}", healthStatus.length() > 0 ? healthStatus.toString() : "所有指标正常");
            } else {
                log.warn("硬件健康检查发现问题: {}", healthStatus.toString());

                // 如果问题严重，尝试重新连接
                // 现在 failureRate 在作用域内可用
                if (secondsSinceLastHeartbeat > 60 || failureRate > 0.5) {
                    log.warn("检测到严重问题，尝试重新连接硬件");
                    attemptReconnect();
                }
            }

        } catch (Exception e) {
            log.error("硬件健康检查异常: {}", e.getMessage(), e);
        }
    }

    /**
     * 尝试重新连接硬件
     */
    private void attemptReconnect() {
        // 检查是否应该执行硬件任务
        if (!shouldExecuteHardwareTasks()) {
            log.debug("模拟模式或硬件已禁用，跳过重新连接");
            return;
        }

        try {
            log.info("开始尝试重新连接硬件...");

            // 先断开现有连接
            carHardwareService.disconnectFromHardware();

            // 等待一段时间
            Thread.sleep(2000);

            // 重新连接
            carHardwareService.connectToHardware();

            log.info("硬件重新连接尝试完成");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("重新连接过程被中断: {}", e.getMessage(), e);
        } catch (Exception e) {
            log.error("重新连接失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 检查心跳状态
     */
    private void checkHeartbeatStatus() {
        // 检查是否应该执行硬件任务
        if (!shouldExecuteHardwareTasks()) {
            return;
        }

        if (!carHardwareService.isConnected()) {
            return;
        }

        long secondsSinceLastHeartbeat = ChronoUnit.SECONDS.between(lastSuccessfulHeartbeat, LocalDateTime.now());

        if (secondsSinceLastHeartbeat > 20) {
            log.warn("心跳信号异常，最后成功心跳在 {} 秒前", secondsSinceLastHeartbeat);

            // 如果超过30秒没有心跳，尝试重新连接
            if (secondsSinceLastHeartbeat > 30) {
                log.error("心跳信号丢失超过30秒，尝试重新连接");
                attemptReconnect();
            }
        }
    }

    /**
     * 连接建立后发送欢迎消息
     */
    private void sendWelcomeAfterConnection() {
        // 检查是否应该执行硬件任务
        if (!shouldExecuteHardwareTasks()) {
            return;
        }

        if (!carHardwareService.isConnected()) {
            return;
        }

        try {
            log.info("连接建立后发送初始化指令...");

            // 发送系统状态查询指令
            HardwareCommand systemStatusCommand = HardwareCommand.builder()
                    .type("SYSTEM")
                    .action("GET_STATUS")
                    .commandId("INIT_" + System.currentTimeMillis())
                    .timestamp(LocalDateTime.now())
                    .build();

            boolean success = carHardwareService.sendCommand(systemStatusCommand);

            if (success) {
                log.info("初始化指令发送成功");
            } else {
                log.warn("初始化指令发送失败");
            }

        } catch (Exception e) {
            log.error("发送初始化指令异常: {}", e.getMessage(), e);
        }
    }

    /**
     * 获取心跳统计信息
     */
    public java.util.Map<String, Object> getHeartbeatStats() {
        java.util.Map<String, Object> stats = new java.util.HashMap<>();

        stats.put("heartbeatCount", heartbeatCount.get());
        stats.put("missedHeartbeats", missedHeartbeats.get());
        stats.put("lastSuccessfulHeartbeat", lastSuccessfulHeartbeat);
        stats.put("lastHeartbeatAttempt", lastHeartbeatAttempt);
        stats.put("lastConnectionChange", lastConnectionChange);
        stats.put("currentConnectionState", lastConnectionState);
        stats.put("isHealthy", isHeartbeatHealthy());

        // 计算心跳间隔
        if (lastSuccessfulHeartbeat != null) {
            long secondsSinceLastHeartbeat = ChronoUnit.SECONDS.between(lastSuccessfulHeartbeat, LocalDateTime.now());
            stats.put("secondsSinceLastHeartbeat", secondsSinceLastHeartbeat);
        }

        return stats;
    }

    /**
     * 检查心跳是否健康
     */
    public boolean isHeartbeatHealthy() {
        // 如果是模拟模式，返回健康状态
        if (hardwareConfig.isSimulated() || !hardwareConfig.isEnabled()) {
            return true;
        }

        if (!carHardwareService.isConnected()) {
            return false;
        }

        if (lastSuccessfulHeartbeat == null) {
            return false;
        }

        long secondsSinceLastHeartbeat = ChronoUnit.SECONDS.between(lastSuccessfulHeartbeat, LocalDateTime.now());
        return secondsSinceLastHeartbeat <= 30 && missedHeartbeats.get() < MAX_MISSED_HEARTBEATS;
    }

    /**
     * 重置心跳计数器
     */
    public void resetHeartbeatCounters() {
        heartbeatCount.set(0);
        missedHeartbeats.set(0);
        lastSuccessfulHeartbeat = LocalDateTime.now();
        log.info("心跳计数器已重置");
    }

    /**
     * 手动触发心跳
     */
    public boolean triggerManualHeartbeat() {
        // 检查是否应该执行硬件任务
        if (!shouldExecuteHardwareTasks()) {
            log.warn("模拟模式或硬件已禁用，无法发送手动心跳");
            return false;
        }

        if (!carHardwareService.isConnected()) {
            log.warn("硬件未连接，无法发送手动心跳");
            return false;
        }

        try {
            HardwareCommand heartbeat = HardwareCommand.createHeartbeatCommand();
            heartbeat.setCommandId("MANUAL_" + System.currentTimeMillis());

            boolean success = carHardwareService.sendCommand(heartbeat);

            if (success) {
                log.info("手动心跳发送成功");
                heartbeatCount.incrementAndGet();
                missedHeartbeats.set(0);
                lastSuccessfulHeartbeat = LocalDateTime.now();
            } else {
                log.warn("手动心跳发送失败");
                missedHeartbeats.incrementAndGet();
            }

            return success;

        } catch (Exception e) {
            log.error("手动心跳发送异常: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * 获取调度器状态摘要
     */
    public String getStatusSummary() {
        StringBuilder summary = new StringBuilder();

        // 检查是否是模拟模式
        if (hardwareConfig.isSimulated()) {
            summary.append("心跳调度器状态: 模拟模式（不执行硬件心跳）");
            return summary.toString();
        }

        if (!hardwareConfig.isEnabled()) {
            summary.append("心跳调度器状态: 硬件连接已禁用");
            return summary.toString();
        }

        summary.append("心跳调度器状态: ");
        summary.append("心跳次数=").append(heartbeatCount.get());
        summary.append(", 丢失心跳=").append(missedHeartbeats.get());
        summary.append(", 连接状态=").append(lastConnectionState ? "已连接" : "未连接");

        if (lastSuccessfulHeartbeat != null) {
            long seconds = ChronoUnit.SECONDS.between(lastSuccessfulHeartbeat, LocalDateTime.now());
            summary.append(", 最后心跳=").append(seconds).append("秒前");
        }

        summary.append(", 健康状态=").append(isHeartbeatHealthy() ? "健康" : "异常");

        return summary.toString();
    }
}