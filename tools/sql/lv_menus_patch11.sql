/* ============================================================================
   律衡 LawDesk · 菜单补丁 11 · 隐藏占位页「案例与类案」
   ----------------------------------------------------------------------------
   3141「案例与类案」仍指向 lvheng/contract/Placeholder，v1.0 不做。
   只隐藏菜单（visible = '1'），不删行、不删页面代码。
   案件研判下的「案例分析 / 类案检索」（3151 / 3152）是另一组页面，这里不动。

   首页入口由前端按标题「案例与类案」或路径 /lv/tools/caselaw 过滤，不写进 entries 数组，
   避免和正在改首页的另一个分支抢同一段数据。

   幂等：重复执行结果相同；行还不存在时影响 0 行，不打断安装包初始化。

   回滚：
     UPDATE sys_menu SET visible = '0'
      WHERE menu_id = 3141
         OR (menu_name = '案例与类案' AND path = 'caselaw'
             AND component = 'lvheng/contract/Placeholder');
   ============================================================================ */

SET NAMES utf8mb4;

UPDATE sys_menu
   SET visible = '1',
       update_by = 'admin',
       update_time = SYSDATE()
 WHERE menu_id = 3141
    OR (menu_name = '案例与类案'
        AND path = 'caselaw'
        AND component = 'lvheng/contract/Placeholder');
