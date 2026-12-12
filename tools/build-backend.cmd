@echo off
chcp 65001 >nul
call D:\律衡\env.cmd
cd /d D:\律衡\ruoyi
call mvn clean package -DskipTests -Dmaven.repo.local=D:\律衡\m2repo -q 2>&1
echo MVN_EXIT=%ERRORLEVEL%
