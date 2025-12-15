// src/main/resources/static/js/control.js
class CarController {
    constructor() {
        this.controlSocket = null;
        this.statusSocket = null;
        this.videoSocket = null;
        this.hardwareSocket = null;

        this.isConnected = false;
        this.isVideoStreaming = false;
        this.isHardwareConnected = false;

        this.currentStatus = {
            speed: 0,
            direction: 'STOP',
            frontDistance: 0,
            leftDistance: 0,
            rightDistance: 0,
            batteryLevel: 100
        };

        // 视频流相关元素
        this.videoElement = document.getElementById('videoStream');
        this.streamStatusElement = document.getElementById('stream-status');
        this.videoPlaceholder = document.getElementById('video-placeholder');
        this.streamStatsElement = document.getElementById('stream-stats');

        // 硬件控制面板元素
        this.hardwareStatusIndicator = document.getElementById('hardware-status-indicator');
        this.hardwareStatsElement = document.getElementById('hardware-stats');
        this.hardwareConnectionStatus = document.getElementById('hardware-connection-status');

        // 传感器显示元素
        this.sensorFrontElement = document.getElementById('sensor-front');
        this.sensorLeftElement = document.getElementById('sensor-left');
        this.sensorRightElement = document.getElementById('sensor-right');
        this.sensorBatteryElement = document.getElementById('sensor-battery');

        // 障碍物警告元素
        this.obstacleWarningElement = document.getElementById('obstacle-warning');
        this.obstacleWarningText = document.getElementById('obstacle-warning-text');
        this.obstacleDistanceElement = document.getElementById('obstacle-distance');

        // 传感器数据显示元素
        this.distanceFrontElement = document.getElementById('distance-front');
        this.distanceLeftElement = document.getElementById('distance-left');
        this.distanceRightElement = document.getElementById('distance-right');
        this.batteryLevelElement = document.getElementById('battery-level');
        this.currentSpeedElement = document.getElementById('current-speed');
        this.carDirectionElement = document.getElementById('car-direction');

        // 电池相关元素
        this.batteryIndicator = document.getElementById('battery-indicator');
        this.batteryPercentElement = document.getElementById('battery-percent');
        this.speedDisplayElement = document.getElementById('speed-display');

        // 控制按钮元素
        this.speedSlider = document.getElementById('speed-slider');
        this.speedValueElement = document.getElementById('speed-value');
        this.carStatusImage = document.getElementById('carStatusImage');

        // 连接状态元素
        this.connectionStatusElement = document.getElementById('connection-status');

        this.init();
    }

    init() {
        // 连接WebSocket
        this.connectControlSocket();
        this.connectStatusSocket();
        this.connectHardwareSocket();

        // 绑定事件
        this.bindEvents();

        // 开始状态轮询
        this.startStatusPolling();

        // 开始硬件状态轮询
        this.startHardwareStatusPolling();
    }

    connectControlSocket() {
        const wsUrl = `ws://${window.location.host}/ws/control`;
        this.controlSocket = new WebSocket(wsUrl);

        this.controlSocket.onopen = (event) => {
            console.log('控制连接已建立');
            this.updateConnectionStatus(true);
            this.showNotification('已连接到小车控制系统', 'success');
        };

        this.controlSocket.onmessage = (event) => {
            const data = JSON.parse(event.data);
            this.handleControlMessage(data);
        };

        this.controlSocket.onclose = (event) => {
            console.log('控制连接已关闭');
            this.updateConnectionStatus(false);
            this.showNotification('控制连接已断开，正在尝试重连...', 'warning');

            // 5秒后重连
            setTimeout(() => this.connectControlSocket(), 5000);
        };

        this.controlSocket.onerror = (error) => {
            console.error('控制连接错误:', error);
        };
    }

    connectStatusSocket() {
        const wsUrl = `ws://${window.location.host}/ws/status`;
        this.statusSocket = new WebSocket(wsUrl);

        this.statusSocket.onopen = (event) => {
            console.log('状态连接已建立');
        };

        this.statusSocket.onmessage = (event) => {
            const data = JSON.parse(event.data);
            this.updateCarStatus(data);
        };

        this.statusSocket.onclose = (event) => {
            console.log('状态连接已关闭');
            // 5秒后重连
            setTimeout(() => this.connectStatusSocket(), 5000);
        };
    }

    connectHardwareSocket() {
        const wsUrl = `ws://${window.location.host}/ws/hardware/status`;
        this.hardwareSocket = new WebSocket(wsUrl);

        this.hardwareSocket.onopen = (event) => {
            console.log('硬件状态WebSocket连接已建立');
            this.updateHardwareStatus(true);
            this.showNotification('已连接到硬件状态服务', 'success');
        };

        this.hardwareSocket.onmessage = (event) => {
            try {
                const data = JSON.parse(event.data);
                this.handleHardwareMessage(data);
            } catch (e) {
                console.error('解析硬件消息失败:', e);
            }
        };

        this.hardwareSocket.onclose = (event) => {
            console.log('硬件状态WebSocket连接已关闭');
            this.updateHardwareStatus(false);
            // 5秒后重连
            setTimeout(() => this.connectHardwareSocket(), 5000);
        };

        this.hardwareSocket.onerror = (error) => {
            console.error('硬件状态WebSocket错误:', error);
            this.updateHardwareStatus(false);
        };
    }

    handleHardwareMessage(data) {
        switch(data.type) {
            case 'WELCOME':
                console.log('硬件服务欢迎消息:', data.message);
                break;

            case 'STATUS':
                this.handleHardwareStatus(data);
                break;

            case 'CONNECTION_STATUS':
                this.handleConnectionStatus(data);
                break;

            case 'SENSOR_DATA':
            case 'SENSOR_UPDATE':
                this.handleSensorData(data.data);
                break;

            case 'CONNECTION_STATS':
            case 'CONNECTION_STATS_UPDATE':
                this.handleConnectionStats(data.stats);
                break;

            case 'COMMAND_STATUS':
                console.log('指令状态:', data.commandType, data.status, data.message);
                this.showNotification(`硬件指令 ${data.commandType} - ${data.status}: ${data.message}`, 'info');
                break;

            case 'SUCCESS':
                this.showNotification(`硬件操作成功: ${data.message}`, 'success');
                break;

            case 'ERROR':
                console.error('硬件错误:', data.error);
                this.showNotification(`硬件错误: ${data.error}`, 'error');
                break;

            case 'PONG':
                // 心跳响应，可以更新延迟信息
                const latency = Date.now() - data.serverTime;
                if (this.hardwareStatsElement) {
                    this.hardwareStatsElement.innerHTML += ` | 延迟: ${latency}ms`;
                }
                break;

            default:
                console.log('未知硬件消息类型:', data.type);
                break;
        }
    }

    handleHardwareStatus(statusData) {
        if (statusData.hardwareConnected !== undefined) {
            this.isHardwareConnected = statusData.hardwareConnected;
            this.updateHardwareStatus(this.isHardwareConnected);
        }

        if (this.hardwareStatsElement) {
            const sessions = statusData.sessionsCount || 0;
            const serviceStatus = statusData.serviceStatus || 'UNKNOWN';
            this.hardwareStatsElement.textContent = `服务状态: ${serviceStatus} | 连接数: ${sessions}`;
        }
    }

    handleConnectionStatus(connectionData) {
        const isConnected = connectionData.connected;
        this.isHardwareConnected = isConnected;
        this.updateHardwareStatus(isConnected);

        if (isConnected) {
            this.showNotification('ESP32-S3 硬件连接成功', 'success');
        } else {
            this.showNotification('ESP32-S3 硬件连接断开', 'warning');
        }
    }

    handleSensorData(sensorData) {
        // 更新传感器显示
        if (sensorData.frontDistance !== undefined) {
            const value = Math.round(sensorData.frontDistance);
            this.updateSensorDisplay('front', value, sensorData.frontDistance);
        }

        if (sensorData.leftDistance !== undefined) {
            const value = Math.round(sensorData.leftDistance);
            this.updateSensorDisplay('left', value, sensorData.leftDistance);
        }

        if (sensorData.rightDistance !== undefined) {
            const value = Math.round(sensorData.rightDistance);
            this.updateSensorDisplay('right', value, sensorData.rightDistance);
        }

        if (sensorData.batteryLevel !== undefined) {
            const value = Math.round(sensorData.batteryLevel);
            this.updateBatteryDisplay(value);
        }

        if (sensorData.speed !== undefined) {
            const value = Math.round(sensorData.speed);
            this.updateSpeedDisplay(value);
        }

        if (sensorData.carStatus !== undefined) {
            this.updateCarDirectionDisplay(sensorData.carStatus);
        }

        // 检查是否有障碍物警告
        if (sensorData.obstacleDetected && sensorData.nearestObstacleDistance) {
            this.showObstacleWarning(sensorData.nearestObstacleDistance,
                sensorData.nearestObstacleDirection || '前方');
        }
    }

    updateSensorDisplay(sensor, value, rawValue) {
        // 更新硬件控制面板中的传感器显示
        const element = this[`sensor${sensor.charAt(0).toUpperCase() + sensor.slice(1)}Element`];
        if (element) {
            const valueElement = element.querySelector('.sensor-display-value');
            if (valueElement) {
                valueElement.textContent = `${value} cm`;
            }

            // 根据距离添加警告样式
            element.className = 'sensor-display-item';
            if (rawValue < 30) {
                element.classList.add('warning');
            }
            if (rawValue < 15) {
                element.classList.add('danger');
            }
        }

        // 更新传感器面板中的显示
        const sensorPanelElement = this[`distance${sensor.charAt(0).toUpperCase() + sensor.slice(1)}Element`];
        if (sensorPanelElement) {
            sensorPanelElement.textContent = value;
        }

        this.currentStatus[`${sensor}Distance`] = rawValue;
    }

    updateBatteryDisplay(level) {
        this.currentStatus.batteryLevel = level;

        // 更新电池百分比显示
        if (this.batteryPercentElement) {
            this.batteryPercentElement.textContent = `${level}%`;
        }

        // 更新电池电平显示
        if (this.batteryLevelElement) {
            this.batteryLevelElement.textContent = `电池: ${level}%`;
        }

        // 更新电池指示器
        this.updateBatteryIndicator(level);

        // 更新硬件控制面板中的电池显示
        if (this.sensorBatteryElement) {
            const valueElement = this.sensorBatteryElement.querySelector('.sensor-display-value');
            if (valueElement) {
                valueElement.textContent = `${level} %`;
            }

            // 根据电量添加警告样式
            this.sensorBatteryElement.className = 'sensor-display-item';
            if (level < 20) {
                this.sensorBatteryElement.classList.add('warning');
            }
            if (level < 10) {
                this.sensorBatteryElement.classList.add('danger');
            }
        }
    }

    updateSpeedDisplay(speed) {
        this.currentStatus.speed = speed;

        if (this.currentSpeedElement) {
            this.currentSpeedElement.textContent = `速度: ${speed}`;
        }

        if (this.speedDisplayElement) {
            this.speedDisplayElement.textContent = speed;
        }

        if (this.speedValueElement) {
            this.speedValueElement.textContent = `${speed}%`;
        }

        if (this.speedSlider) {
            this.speedSlider.value = speed;
        }
    }

    updateCarDirectionDisplay(direction) {
        this.currentStatus.direction = direction;

        if (this.carDirectionElement) {
            this.carDirectionElement.textContent = `状态: ${direction}`;
        }

        // 更新小车状态图片
        this.switchCarStatusImage(direction);
    }

    handleConnectionStats(stats) {
        if (this.hardwareStatsElement) {
            const connected = stats.isConnected ? '已连接' : '未连接';
            const commands = stats.totalCommandsSent || 0;
            const failed = stats.totalCommandsFailed || 0;
            const pending = stats.pendingCommands || 0;

            this.hardwareStatsElement.textContent =
                `连接: ${connected} | 指令: ${commands} | 失败: ${failed} | 等待: ${pending}`;
        }
    }

    updateHardwareStatus(connected) {
        this.isHardwareConnected = connected;

        // 更新硬件状态指示器
        if (this.hardwareStatusIndicator) {
            this.hardwareStatusIndicator.className =
                `hardware-status-indicator ${connected ? 'connected' : 'disconnected'}`;
        }

        // 更新硬件连接状态文本
        if (this.hardwareConnectionStatus) {
            this.hardwareConnectionStatus.textContent = connected ? '硬件已连接' : '硬件未连接';
        }

        // 更新控制按钮状态
        this.updateControlButtonsState();
    }

    updateControlButtonsState() {
        const isEnabled = this.isHardwareConnected;

        // 控制按钮
        const controlButtons = [
            'btn-forward', 'btn-backward', 'btn-left', 'btn-right',
            'btn-stop', 'btn-emergency'
        ];

        controlButtons.forEach(btnId => {
            const button = document.getElementById(btnId);
            if (button) {
                button.disabled = !isEnabled;
                button.title = isEnabled ? '' : '请先连接硬件';
                if (!isEnabled) {
                    button.style.opacity = '0.5';
                    button.style.cursor = 'not-allowed';
                } else {
                    button.style.opacity = '1';
                    button.style.cursor = 'pointer';
                }
            }
        });

        // 速度滑块
        if (this.speedSlider) {
            this.speedSlider.disabled = !isEnabled;
        }

        if (this.speedValueElement) {
            this.speedValueElement.textContent = isEnabled ?
                `${this.currentStatus.speed || 0}%` : '--';
        }

        // 摄像头控制按钮
        const cameraButtons = [
            'btn-camera-up', 'btn-camera-down', 'btn-camera-left',
            'btn-camera-right', 'btn-camera-center'
        ];

        cameraButtons.forEach(btnId => {
            const button = document.getElementById(btnId);
            if (button) {
                button.disabled = !isEnabled;
                button.title = isEnabled ? '' : '请先连接硬件';
            }
        });
    }

    showObstacleWarning(distance, direction) {
        if (!this.obstacleWarningElement || distance >= 30) {
            return;
        }

        let warningText = '';

        if (distance < 15) {
            warningText = '⚠️ 紧急！前方障碍物！';
        } else if (distance < 30) {
            warningText = '⚠️ 警告！前方有障碍物';
        }

        if (this.obstacleWarningText) {
            this.obstacleWarningText.textContent = warningText;
        }

        if (this.obstacleDistanceElement) {
            this.obstacleDistanceElement.textContent = `距离: ${distance.toFixed(1)}cm`;
        }

        this.obstacleWarningElement.style.display = 'block';

        // 3秒后自动隐藏警告
        setTimeout(() => {
            this.obstacleWarningElement.style.display = 'none';
        }, 3000);
    }

    connectVideoSocket() {
        const wsProtocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
        const wsUrl = `${wsProtocol}//${window.location.host}/ws/video`;

        this.videoSocket = new WebSocket(wsUrl);

        this.videoSocket.onopen = (event) => {
            console.log('视频WebSocket连接已建立');
            this.isVideoStreaming = true;
            this.updateVideoStreamStatus('已连接', 'connected');
            this.showNotification('视频流连接成功', 'success');

            // 请求开始视频流
            this.videoSocket.send('start');
        };

        this.videoSocket.onmessage = (event) => {
            try {
                const data = JSON.parse(event.data);

                if (data.type === 'video_frame') {
                    // 显示视频帧
                    this.displayVideoFrame(data.frame);

                    // 更新传感器数据（如果包含）
                    if (data.sensors) {
                        this.updateSensorDataFromVideo(data.sensors);
                    }
                } else if (data.type === 'control') {
                    console.log('视频控制消息:', data);
                }
            } catch (e) {
                // 如果是base64图像数据
                if (event.data.startsWith('data:image/jpeg;base64,')) {
                    this.videoElement.src = event.data;
                    this.videoElement.style.display = 'block';
                    if (this.videoPlaceholder) {
                        this.videoPlaceholder.style.display = 'none';
                    }
                }
            }
        };

        this.videoSocket.onclose = (event) => {
            console.log('视频WebSocket连接已关闭');
            this.isVideoStreaming = false;
            this.updateVideoStreamStatus('已断开', 'disconnected');
            this.showNotification('视频流已断开', 'warning');
        };

        this.videoSocket.onerror = (error) => {
            console.error('视频WebSocket错误:', error);
            this.updateVideoStreamStatus('连接错误', 'error');
        };
    }

    startMJPEGStream() {
        // 如果硬件已连接，使用硬件配置的视频流地址
        const carIp = this.isHardwareConnected ? '192.168.4.1' : window.location.host;
        const streamUrl = `http://${carIp}/api/video/stream`;

        console.log('开始MJPEG视频流:', streamUrl);

        this.videoElement.src = streamUrl;
        this.videoElement.style.display = 'block';
        this.isVideoStreaming = true;

        if (this.videoPlaceholder) {
            this.videoPlaceholder.style.display = 'none';
        }

        this.updateVideoStreamStatus('正在连接...', 'connecting');

        // 监听图像加载事件
        this.videoElement.onload = () => {
            this.updateVideoStreamStatus('已连接', 'connected');
            this.startStreamStatsUpdate();
        };

        this.videoElement.onerror = () => {
            this.updateVideoStreamStatus('连接失败', 'error');
            this.isVideoStreaming = false;
            this.showNotification('视频流连接失败', 'error');
        };
    }

    stopVideoStream() {
        if (this.videoSocket && this.videoSocket.readyState === WebSocket.OPEN) {
            this.videoSocket.send('stop');
            this.videoSocket.close();
        }

        if (this.videoElement) {
            this.videoElement.src = '';
            this.videoElement.style.display = 'none';
        }

        if (this.videoPlaceholder) {
            this.videoPlaceholder.style.display = 'flex';
        }

        this.isVideoStreaming = false;
        this.updateVideoStreamStatus('已停止', 'disconnected');
        this.stopStreamStatsUpdate();
    }

    updateVideoStreamStatus(text, statusClass) {
        if (this.streamStatusElement) {
            this.streamStatusElement.textContent = text;
            this.streamStatusElement.className = `stream-status ${statusClass}`;
        }
    }

    displayVideoFrame(base64Frame) {
        if (this.videoElement && base64Frame) {
            this.videoElement.src = 'data:image/jpeg;base64,' + base64Frame;
            this.videoElement.style.display = 'block';

            if (this.videoPlaceholder) {
                this.videoPlaceholder.style.display = 'none';
            }
        }
    }

    updateSensorDataFromVideo(sensors) {
        if (sensors.front !== undefined) {
            this.distanceFrontElement.textContent = Math.round(sensors.front);
        }
        if (sensors.left !== undefined) {
            this.distanceLeftElement.textContent = Math.round(sensors.left);
        }
        if (sensors.right !== undefined) {
            this.distanceRightElement.textContent = Math.round(sensors.right);
        }
    }

    controlCamera(action) {
        const commands = {
            'up': { type: 'CAMERA', action: 'TILT_UP' },
            'down': { type: 'CAMERA', action: 'TILT_DOWN' },
            'left': { type: 'CAMERA', action: 'PAN_LEFT' },
            'right': { type: 'CAMERA', action: 'PAN_RIGHT' },
            'center': { type: 'CAMERA', action: 'CENTER' }
        };

        if (commands[action]) {
            this.sendCommand(commands[action].type, commands[action].action);
        }
    }

    startStreamStatsUpdate() {
        this.streamStatsInterval = setInterval(() => {
            if (this.streamStatsElement) {
                const fps = Math.floor(Math.random() * 10) + 20;
                const resolution = '640x480';
                const delay = Math.floor(Math.random() * 50) + 50;

                this.streamStatsElement.textContent =
                    `FPS: ${fps} | 分辨率: ${resolution} | 延迟: ${delay}ms`;
            }
        }, 1000);
    }

    stopStreamStatsUpdate() {
        if (this.streamStatsInterval) {
            clearInterval(this.streamStatsInterval);
            this.streamStatsInterval = null;
        }

        if (this.streamStatsElement) {
            this.streamStatsElement.textContent = 'FPS: -- | 分辨率: -- | 延迟: --ms';
        }
    }

    handleControlMessage(data) {
        switch(data.type) {
            case 'WELCOME':
                console.log('欢迎消息:', data.message);
                break;

            case 'ACK':
                console.log('命令确认:', data.command, data.status);
                this.showNotification(`命令 ${data.command} 已执行`, 'info');
                break;

            case 'STATUS_UPDATE':
                this.updateCarStatus(data);
                break;

            case 'ERROR':
                console.error('服务器错误:', data.message);
                this.showNotification(`错误: ${data.message}`, 'error');
                break;
        }
    }

    updateCarStatus(statusData) {
        this.currentStatus = {
            ...this.currentStatus,
            ...statusData
        };

        // 更新UI
        this.updateStatusDisplay();
    }

    updateStatusDisplay() {
        // 更新传感器数据
        if (this.distanceFrontElement) {
            this.distanceFrontElement.textContent = this.currentStatus.frontDistance || '--';
        }
        if (this.distanceLeftElement) {
            this.distanceLeftElement.textContent = this.currentStatus.leftDistance || '--';
        }
        if (this.distanceRightElement) {
            this.distanceRightElement.textContent = this.currentStatus.rightDistance || '--';
        }
        if (this.batteryLevelElement) {
            this.batteryLevelElement.textContent = this.currentStatus.batteryLevel || '100';
        }
        if (this.currentSpeedElement) {
            this.currentSpeedElement.textContent = this.currentStatus.speed || '0';
        }
        if (this.carDirectionElement) {
            this.carDirectionElement.textContent = this.currentStatus.direction || 'STOP';
        }

        // 更新速度滑块
        if (this.speedSlider && this.speedValueElement) {
            this.speedSlider.value = this.currentStatus.speed || 0;
            this.speedValueElement.textContent = `${this.currentStatus.speed}%`;
        }

        // 更新电池指示器
        this.updateBatteryIndicator(this.currentStatus.batteryLevel);
    }

    updateBatteryIndicator(level) {
        if (!this.batteryIndicator) return;

        this.batteryIndicator.style.width = `${level}%`;

        if (level > 50) {
            this.batteryIndicator.style.backgroundColor = '#2ecc71';
        } else if (level > 20) {
            this.batteryIndicator.style.backgroundColor = '#f39c12';
        } else {
            this.batteryIndicator.style.backgroundColor = '#e74c3c';
        }
    }

    updateConnectionStatus(connected) {
        this.isConnected = connected;
        if (this.connectionStatusElement) {
            this.connectionStatusElement.textContent = connected ? '已连接' : '未连接';
            this.connectionStatusElement.className = connected ? 'connected' : 'disconnected';
        }
    }

    sendCommand(command, value = null) {
        console.log('发送命令:', command, '值:', value);

        // 检查硬件连接状态
        if (!this.isHardwareConnected && command !== 'CONNECT_HARDWARE') {
            this.showNotification('硬件未连接，无法发送指令', 'warning');
            return;
        }

        // 1. 切换状态图片
        this.switchCarStatusImage(command);

        // 2. 通过WebSocket发送指令
        if (this.controlSocket && this.controlSocket.readyState === WebSocket.OPEN) {
            this.controlSocket.send(JSON.stringify({
                command: command,
                value: value,
                timestamp: Date.now()
            }));
            console.log('指令已发送:', command);
        } else {
            this.showNotification('控制连接未就绪，请等待连接建立', 'warning');
        }
    }

    switchCarStatusImage(command) {
        if (!this.carStatusImage) {
            console.warn('未找到状态图片元素');
            return;
        }

        const imgMap = {
            'FORWARD': 'car_forward.png',
            'BACKWARD': 'car_backward.png',
            'LEFT': 'car_left.png',
            'RIGHT': 'car_right.png',
            'STOP': 'car_stop.png',
            'EMERGENCY_STOP': 'car_stop.png',
            'SPEED': 'car_stop.png'
        };

        const imgName = imgMap[command.toUpperCase()] || 'car_stop.png';
        console.log('切换图片至:', `/img/${imgName}`);

        // 切换图片源
        this.carStatusImage.src = `/img/${imgName}`;

        // 添加视觉反馈
        this.carStatusImage.style.opacity = '0.7';
        setTimeout(() => {
            this.carStatusImage.style.opacity = '1';
        }, 150);
    }

    bindEvents() {
        // 方向按钮
        document.getElementById('btn-forward')?.addEventListener('click', () => {
            this.sendCommand('FORWARD');
        });

        document.getElementById('btn-backward')?.addEventListener('click', () => {
            this.sendCommand('BACKWARD');
        });

        document.getElementById('btn-left')?.addEventListener('click', () => {
            this.sendCommand('LEFT');
        });

        document.getElementById('btn-right')?.addEventListener('click', () => {
            this.sendCommand('RIGHT');
        });

        document.getElementById('btn-stop')?.addEventListener('click', () => {
            this.sendCommand('STOP');
        });

        // 紧急停止按钮
        document.getElementById('btn-emergency')?.addEventListener('click', () => {
            if (confirm('确定要紧急停止吗？')) {
                this.sendCommand('EMERGENCY_STOP');
            }
        });

        // 速度滑块
        if (this.speedSlider && this.speedValueElement) {
            this.speedSlider.addEventListener('input', (e) => {
                const value = e.target.value;
                this.speedValueElement.textContent = `${value}%`;
            });

            this.speedSlider.addEventListener('change', (e) => {
                const value = e.target.value;
                this.sendCommand('SPEED', value);
            });
        }

        // 硬件控制按钮
        document.getElementById('btn-connect-hardware')?.addEventListener('click', () => {
            this.connectToHardware();
        });

        document.getElementById('btn-disconnect-hardware')?.addEventListener('click', () => {
            this.disconnectHardware();
        });

        document.getElementById('btn-reconnect-hardware')?.addEventListener('click', () => {
            this.reconnectHardware();
        });

        document.getElementById('btn-get-hardware-info')?.addEventListener('click', () => {
            this.getHardwareInfo();
        });

        // 视频流控制按钮
        document.getElementById('btn-stream-start')?.addEventListener('click', () => {
            this.startMJPEGStream();
        });

        document.getElementById('btn-stream-stop')?.addEventListener('click', () => {
            this.stopVideoStream();
        });

        // 摄像头控制按钮
        document.getElementById('btn-camera-up')?.addEventListener('click', () => {
            this.controlCamera('up');
        });

        document.getElementById('btn-camera-down')?.addEventListener('click', () => {
            this.controlCamera('down');
        });

        document.getElementById('btn-camera-left')?.addEventListener('click', () => {
            this.controlCamera('left');
        });

        document.getElementById('btn-camera-right')?.addEventListener('click', () => {
            this.controlCamera('right');
        });

        document.getElementById('btn-camera-center')?.addEventListener('click', () => {
            this.controlCamera('center');
        });

        // 键盘控制
        document.addEventListener('keydown', (e) => {
            this.handleKeyDown(e);
        });

        // 触摸设备的手势控制
        this.initTouchControls();
    }

    connectToHardware() {
        if (this.hardwareSocket && this.hardwareSocket.readyState === WebSocket.OPEN) {
            this.hardwareSocket.send(JSON.stringify({
                type: 'CONTROL',
                action: 'CONNECT'
            }));
            this.showNotification('已发送连接硬件请求', 'info');
        } else {
            this.showNotification('硬件状态连接未就绪', 'warning');
        }
    }

    disconnectHardware() {
        if (confirm('确定要断开硬件连接吗？')) {
            if (this.hardwareSocket && this.hardwareSocket.readyState === WebSocket.OPEN) {
                this.hardwareSocket.send(JSON.stringify({
                    type: 'CONTROL',
                    action: 'DISCONNECT'
                }));
                this.showNotification('已发送断开连接请求', 'info');
            }
        }
    }

    reconnectHardware() {
        if (this.hardwareSocket && this.hardwareSocket.readyState === WebSocket.OPEN) {
            this.hardwareSocket.send(JSON.stringify({
                type: 'CONTROL',
                action: 'RECONNECT'
            }));
            this.showNotification('已发送重新连接请求', 'info');
        }
    }

    getHardwareInfo() {
        if (this.hardwareSocket && this.hardwareSocket.readyState === WebSocket.OPEN) {
            this.hardwareSocket.send(JSON.stringify({
                type: 'GET_HARDWARE_INFO'
            }));
            this.showNotification('正在获取硬件信息...', 'info');
        }
    }

    handleKeyDown(event) {
        switch(event.key) {
            case 'ArrowUp':
            case 'w':
            case 'W':
                event.preventDefault();
                this.sendCommand('FORWARD');
                break;

            case 'ArrowDown':
            case 's':
            case 'S':
                event.preventDefault();
                this.sendCommand('BACKWARD');
                break;

            case 'ArrowLeft':
            case 'a':
            case 'A':
                event.preventDefault();
                this.sendCommand('LEFT');
                break;

            case 'ArrowRight':
            case 'd':
            case 'D':
                event.preventDefault();
                this.sendCommand('RIGHT');
                break;

            case ' ':
                event.preventDefault();
                this.sendCommand('STOP');
                break;

            case 'Escape':
                event.preventDefault();
                this.sendCommand('EMERGENCY_STOP');
                break;
        }
    }

    initTouchControls() {
        // 这里可以添加触摸手势控制逻辑
    }

    startStatusPolling() {
        // 定期发送状态请求
        setInterval(() => {
            if (this.controlSocket && this.controlSocket.readyState === WebSocket.OPEN) {
                this.controlSocket.send('GET_STATUS');
            }
        }, 1000);
    }

    startHardwareStatusPolling() {
        // 定期发送心跳/PING
        setInterval(() => {
            if (this.hardwareSocket && this.hardwareSocket.readyState === WebSocket.OPEN) {
                this.hardwareSocket.send(JSON.stringify({
                    type: 'PING'
                }));
            }
        }, 10000);

        // 定期获取硬件状态
        setInterval(() => {
            if (this.hardwareSocket && this.hardwareSocket.readyState === WebSocket.OPEN) {
                this.hardwareSocket.send(JSON.stringify({
                    type: 'GET_STATUS'
                }));
            }
        }, 3000);

        // 定期获取传感器数据
        setInterval(() => {
            if (this.hardwareSocket && this.hardwareSocket.readyState === WebSocket.OPEN) {
                this.hardwareSocket.send(JSON.stringify({
                    type: 'GET_SENSORS'
                }));
            }
        }, 1000);
    }

    showNotification(message, type = 'info') {
        const notification = document.createElement('div');
        notification.className = `notification notification-${type}`;
        notification.innerHTML = `
            <span class="notification-icon">${type === 'error' ? '⚠️' : 'ℹ️'}</span>
            <span class="notification-text">${message}</span>
        `;

        const container = document.getElementById('notification-container') ||
            this.createNotificationContainer();

        container.appendChild(notification);

        // 3秒后自动移除
        setTimeout(() => {
            notification.style.opacity = '0';
            notification.style.transform = 'translateY(-10px)';
            setTimeout(() => notification.remove(), 300);
        }, 3000);
    }

    createNotificationContainer() {
        const container = document.createElement('div');
        container.id = 'notification-container';
        container.style.cssText = `
            position: fixed;
            top: 20px;
            right: 20px;
            z-index: 1000;
        `;
        document.body.appendChild(container);
        return container;
    }

    getStatus() {
        return this.currentStatus;
    }

    isCarConnected() {
        return this.isConnected;
    }
}

// 页面加载完成后初始化
document.addEventListener('DOMContentLoaded', () => {
    window.carController = new CarController();

    // 添加一些CSS样式
    const style = document.createElement('style');
    style.textContent = `
        .notification {
            background: white;
            padding: 12px 16px;
            margin-bottom: 10px;
            border-radius: 8px;
            box-shadow: 0 4px 12px rgba(0,0,0,0.15);
            display: flex;
            align-items: center;
            min-width: 300px;
            transition: all 0.3s ease;
        }
        
        .notification-success {
            border-left: 4px solid #2ecc71;
        }
        
        .notification-error {
            border-left: 4px solid #e74c3c;
        }
        
        .notification-warning {
            border-left: 4px solid #f39c12;
        }
        
        .notification-info {
            border-left: 4px solid #3498db;
        }
        
        .notification-icon {
            margin-right: 10px;
            font-size: 1.2em;
        }
        
        .stream-status {
            padding: 5px 10px;
            border-radius: 4px;
            font-size: 0.9em;
            font-weight: bold;
        }
        
        .stream-status.connecting {
            background-color: #fff3cd;
            color: #856404;
        }
        
        .stream-status.connected {
            background-color: #d4edda;
            color: #155724;
        }
        
        .stream-status.error {
            background-color: #f8d7da;
            color: #721c24;
        }
        
        .stream-status.disconnected {
            background-color: #f8f9fa;
            color: #6c757d;
        }
        
        /* 硬件控制面板样式 */
        .hardware-control-panel {
            background-color: #f8f9fa;
            border: 1px solid #dee2e6;
            border-radius: 8px;
            padding: 15px;
            margin-bottom: 20px;
        }
        
        .hardware-control-panel h3 {
            margin-top: 0;
            color: #343a40;
        }
        
        .hardware-button {
            padding: 8px 15px;
            margin: 5px;
            border: none;
            border-radius: 4px;
            cursor: pointer;
            font-size: 0.9em;
        }
        
        .hardware-button.connect {
            background-color: #28a745;
            color: white;
        }
        
        .hardware-button.disconnect {
            background-color: #dc3545;
            color: white;
        }
        
        .hardware-button.reconnect {
            background-color: #ffc107;
            color: #212529;
        }
        
        .hardware-button.info {
            background-color: #17a2b8;
            color: white;
        }
        
        .hardware-button:disabled {
            background-color: #6c757d;
            cursor: not-allowed;
        }
    `;
    document.head.appendChild(style);
});