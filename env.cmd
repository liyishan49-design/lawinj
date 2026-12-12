@echo off
chcp 65001 >nul
rem 律衡(lvheng) RuoYi 移植版 · 构建环境变量（仅当前会话生效，不污染全局 PATH）
rem 用法：在 cmd 里先 call D:\律衡\env.cmd 再执行 mvn / npm / java
set "JAVA_HOME=D:\律衡\jdk"
set "MAVEN_HOME=D:\律衡\maven"
set "NODE_HOME=D:\律衡\node18"
set "MYSQL_HOME=D:\律衡\mysql"
set "REDIS_HOME=D:\律衡\redis"
set "PATH=%JAVA_HOME%\bin;%MAVEN_HOME%\bin;%NODE_HOME%;%MYSQL_HOME%\bin;%REDIS_HOME%;%PATH%"
echo [lvheng] JAVA_HOME=%JAVA_HOME%
echo [lvheng] MAVEN_HOME=%MAVEN_HOME%
echo [lvheng] NODE_HOME=%NODE_HOME%
