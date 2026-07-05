@echo off
chcp 65001 >nul
echo ========================================
echo   CodeCollab 启动脚本
echo ========================================
echo.
echo 请选择:
echo   1. 启动服务器
echo   2. 启动客户端
echo.

set /p choice="输入 1 或 2: "

if "%choice%"=="1" (
    echo 正在启动服务器...
    java -cp target\codecollab-1.0.0.jar com.codecollab.server.ChatServer
) else if "%choice%"=="2" (
    echo 正在启动客户端...
    java -cp target\codecollab-1.0.0.jar com.codecollab.client.Launcher
) else (
    echo 无效选择
)

pause
