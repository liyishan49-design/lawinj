<template>
  <group-page
    group-code="hr"
    page-title="行政人事"
    en-name="HR ADMIN"
    intro="请假、外出、出差、加班值班、人员异动与印章借出登记，统一由部门负责人与所内管理审批。"
  />
</template>

<script>
import GroupPage from './GroupPage.vue'

/** 行政人事：请假 / 外出报备 / 出差 / 加班值班 / 入职转正调岗离职 / 印章借出。 */
export default {
  name: 'LvApprovalHr',
  components: { GroupPage }
}
</script>

<style lang="scss" scoped>
/* 本页只负责把分组编码与文案传给 GroupPage，具体样式集中在 GroupPage.vue；
   这里仅统一页头说明的行宽，保证三张分组页读起来一致。 */
.lv-approval-group ::v-deep .lv-page-sub {
  max-width: 760px;
}
</style>
