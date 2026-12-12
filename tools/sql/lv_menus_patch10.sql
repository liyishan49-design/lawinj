/* ============================================================================
   律衡 LawDesk · 菜单补丁 10 · 隐藏「数据监控（Druid）」
   ----------------------------------------------------------------------------
   律所用户用不到 Druid 监控页，而且演示环境里这个页面打不开。
   只把菜单隐藏（visible = '1'），不删 sys_menu 行，也不动 monitor/druid 的代码。

   匹配：menu_id = 111（若依初始「数据监控」），或路由就是 druid 监控页。
   幂等：重复执行结果相同；行还不存在时影响 0 行，不打断安装包初始化。

   回滚：
     UPDATE sys_menu SET visible = '0'
      WHERE menu_id = 111
         OR (path = 'druid' AND component = 'monitor/druid/index');
   ============================================================================ */

SET NAMES utf8mb4;

UPDATE sys_menu
   SET visible = '1',
       update_by = 'admin',
       update_time = SYSDATE()
 WHERE menu_id = 111
    OR (path = 'druid' AND component = 'monitor/druid/index');
