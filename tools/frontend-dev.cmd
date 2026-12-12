@echo off
cd /d D:\\律衡\\ruoyi-ui
set PATH=D:\\律衡\\node18;%PATH%
call D:\\律衡\\node18\\npm.cmd run dev > D:\\律衡\\tools\\frontend.log 2>&1
