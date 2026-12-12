<template>
  <div class="lv-page lv-case-page">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">案件台账 <em>CASE LEDGER</em></h2>
        <p class="lv-page-sub">登记在办案件、跟踪举证与开庭等关键期限；未来 30 天内到期的节点在面板上方统一提示。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" class="lv-ai-btn" icon="el-icon-magic-stick" @click="openAi">AI 识别建档</el-button>
        <el-button size="small" type="primary" icon="el-icon-plus" @click="openCreate">新建案件</el-button>
      </div>
    </div>

    <!-- 到期统计：四张关键指标 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">30 天内到期</div>
        <div class="lv-stat-value lv-num">{{ upcoming.length }}</div>
        <div class="lv-stat-foot">{{ upcomingError ? '到期事项加载失败' : '含已过期节点' }}</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">7 天内到期</div>
        <div class="lv-stat-value is-seal lv-num">{{ statSoon }}</div>
        <div class="lv-stat-foot">今天至第 7 天</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已超期</div>
        <div class="lv-stat-value is-high lv-num">{{ statOverdue }}</div>
        <div class="lv-stat-foot">需尽快处理</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">本月到期</div>
        <div class="lv-stat-value lv-num">{{ upcoming.filter(item => String(item.date || '').slice(0, 7) === new Date().getFullYear() + '-' + String(new Date().getMonth() + 1).padStart(2, '0')).length }}</div>
        <div class="lv-stat-foot">本自然月内的到期节点</div>
      </div>
    </div>

    <!-- 筛选 + 列表 -->
    <div class="lv-panel lv-table-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>案件列表</h3>
          <span class="count">共 {{ total }} 件</span>
        </div>
        <div class="lv-panel-tools">
          <span class="lv-toolbar-meta">按案件名 / 大类 / 进度 / 律师组合筛选</span>
        </div>
      </div>
      <div class="lv-toolbar lv-toolbar--inset">
        <el-input
          v-model="query.name"
          size="small"
          clearable
          placeholder="按案件名搜索"
          class="lv-toolbar-input"
          @keyup.enter.native="handleQuery"
          @clear="handleQuery"
        >
          <i slot="prefix" class="el-icon-search" />
        </el-input>
        <el-select v-model="query.caseCategory" size="small" clearable placeholder="全部大类" class="lv-toolbar-select" @change="onFilterCategory">
          <el-option v-for="item in categories" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="query.status" size="small" clearable placeholder="全部进度" class="lv-toolbar-select" @change="handleQuery">
          <el-option v-for="item in filterStages" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select
          v-model="query.lawyerId"
          size="small"
          clearable
          filterable
          placeholder="负责律师"
          class="lv-toolbar-select"
          @change="handleQuery"
        >
          <el-option v-for="item in lawyers" :key="item.userId" :label="item.nickName || item.userName" :value="item.userId" />
        </el-select>
        <span class="spacer" />
        <span class="lv-toolbar-meta">{{ hasFilter ? '已按条件筛选' : '全部案件' }}</span>
        <el-button size="small" type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button>
        <el-button size="small" icon="el-icon-refresh-left" @click="resetQuery">重置</el-button>
      </div>
      <div class="lv-panel-body">
        <lv-skeleton v-if="loading && !list.length" type="table" :rows="8" :cols="8" />
        <el-table ref="caseTable" v-else :data="list" class="lv-case-table" :row-class-name="rowClass">
          <el-table-column label="#" width="56" align="right">
            <template slot-scope="{ row, $index }">
              <span class="lv-num">{{ (query.pageNum - 1) * query.pageSize + $index + 1 }}</span>
            </template>
          </el-table-column>
          <el-table-column label="案件名" min-width="240" show-overflow-tooltip>
            <template slot-scope="{ row }">
              <button type="button" class="lv-case-name" @click="openView(row.id)">{{ row.name }}</button>
              <i v-if="row.note" class="el-icon-chat-dot-round lv-case-note" :title="row.note" />
              <span class="lv-cell-sub">{{ row.party || '当事人未填' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" min-width="168" show-overflow-tooltip>
            <template slot-scope="{ row }">
              <span class="lv-pill lv-pill--muted">{{ typeLabel(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="案号" width="180" show-overflow-tooltip>
            <template slot-scope="{ row }">
              <span v-if="row.caseNo" class="lv-caseno">{{ row.caseNo }}</span>
              <span v-else class="lv-cell-sub">未立案</span>
            </template>
          </el-table-column>
          <el-table-column label="标的额" width="112" align="right">
            <template slot-scope="{ row }">
              <span v-if="row.amount" class="lv-num">{{ money(row.amount) }}</span>
              <span v-else class="lv-cell-sub">—</span>
            </template>
          </el-table-column>
          <el-table-column label="负责律师" width="110" show-overflow-tooltip>
            <template slot-scope="{ row }">{{ row.lawyerName || '—' }}</template>
          </el-table-column>
          <el-table-column :label="courtColumnLabel" min-width="150" show-overflow-tooltip>
            <template slot-scope="{ row }">{{ row.court || '—' }}</template>
          </el-table-column>
          <el-table-column label="案件进度" width="108">
            <template slot-scope="{ row }">
              <span class="lv-pill" :class="statusPill(row.status)">{{ statusLabel(row.status) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="最近期限" width="168">
            <template slot-scope="{ row }">
              <span v-if="nearestDeadline(row.id)" class="lv-ddl-cell" :class="urgencyClass(nearestDeadline(row.id))">
                <span class="lv-ddl-cell-date lv-num">{{ nearestDeadline(row.id).dateOnly }}</span>
                <span class="lv-cell-sub">{{ nearestDeadline(row.id).label || '期限' }}</span>
                <span class="lv-ddl-cell-days">{{ nearestDeadline(row.id).dayText }}</span>
              </span>
              <span v-else class="lv-cell-sub">{{ deadlineLoaded(row.id) ? '暂无期限' : '读取中…' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="148">
            <template slot-scope="{ row }">
              <span class="lv-num">{{ fmtTime(row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="214" fixed="right">
            <template slot-scope="{ row }">
              <el-button type="text" size="small" @click="openView(row.id)">查看</el-button>
              <el-button type="text" size="small" @click="openCalc(row)">精算</el-button>
              <el-button type="text" size="small" @click="openDraft(row)">文书</el-button>
              <el-button type="text" size="small" @click="openEdit(row.id)">编辑</el-button>
              <el-button type="text" size="small" class="lv-danger-text" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>

          <div slot="empty" class="lv-table-empty">
            <div v-if="listError" class="lv-empty">
              <span class="lv-empty-mark">!</span>
              <div class="lv-empty-title">案件列表加载失败</div>
              <div class="lv-empty-desc">{{ listError }}</div>
              <div class="lv-empty-actions">
                <el-button size="small" type="primary" icon="el-icon-refresh" @click="getList">重试</el-button>
              </div>
            </div>
            <div v-else class="lv-empty">
              <span class="lv-empty-mark">案</span>
              <div class="lv-empty-title">{{ emptyText }}</div>
              <div class="lv-empty-desc">案件登记后可在此跟踪举证、开庭、上诉等期限节点。</div>
              <div class="lv-empty-actions">
                <el-button v-if="!hasFilter" size="small" type="primary" icon="el-icon-plus" @click="openCreate">新建案件</el-button>
                <el-button v-else size="small" icon="el-icon-refresh-left" @click="resetQuery">清空筛选</el-button>
              </div>
            </div>
          </div>
        </el-table>
      </div>
      <div class="lv-panel-foot">
        <span class="lv-foot-hint">共 {{ total }} 件 · 点击案件名可查看详情与期限，操作列可编辑或删除</span>
        <el-pagination
          background
          :current-page="query.pageNum"
          :page-size="query.pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="onSizeChange"
          @current-change="onPageChange"
        />
      </div>
    </div>

    <!-- 新建 / 编辑 -->
    <el-dialog
      :title="isEdit ? '编辑案件' : '新建案件'"
      :visible.sync="dialogVisible"
      width="880px"
      append-to-body
      :close-on-click-modal="false"
      custom-class="lv-case-dialog"
    >
      <el-form ref="caseForm" :model="form" :rules="rules" label-width="96px" size="small" class="lv-case-form">
        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item label="案件名" prop="name">
              <el-input v-model="form.name" maxlength="120" placeholder="如：某某公司买卖合同纠纷" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="负责律师">
              <el-select v-model="form.lawyerId" clearable filterable placeholder="选择承办律师" class="lv-full">
                <el-option v-for="item in lawyers" :key="item.userId" :label="item.nickName || item.userName" :value="item.userId" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="案件大类" prop="caseCategory">
              <el-select v-model="form.caseCategory" placeholder="民事或刑事" class="lv-full" @change="onCategoryChange">
                <el-option v-for="item in categories" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="案件进度">
              <el-select v-model="form.status" placeholder="请选择进度" class="lv-full">
                <el-option v-for="item in stageOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="细分类型">
              <el-cascader
                v-model="form.subtypePath"
                :options="subtypeTree"
                :props="cascaderProps"
                filterable
                clearable
                :disabled="!form.caseCategory"
                placeholder="按案由逐级选择"
                class="lv-full"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="具体类型">
              <el-input v-model="form.caseTypeCustom" maxlength="100" :placeholder="customPlaceholder" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item :label="formForumLabel">
              <el-input v-model="form.court" maxlength="100" :placeholder="form.caseCategory === '刑事' ? '如：杭州市人民检察院' : '如：杭州市中级人民法院'" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.note" type="textarea" :rows="2" maxlength="300" show-word-limit placeholder="办案要点等（选填）" />
            </el-form-item>
          </el-col>
        </el-row>

        <div class="lv-party-editor">
          <div class="lv-section-title">
            当事人
            <span class="en">PARTIES</span>
            <span class="count">{{ namedPartyCount }}</span>
            <el-button type="text" size="small" icon="el-icon-plus" class="lv-ddl-editor-add" @click="addParty">添加</el-button>
          </div>
          <div v-for="(item, index) in form.parties" :key="item._key" class="lv-party-block">
            <div class="lv-party-line">
              <el-select v-model="item.role" size="small" class="lv-party-role">
                <el-option v-for="role in partyRoles" :key="role.value" :label="role.label" :value="role.value" />
              </el-select>
              <el-input v-model="item.name" size="small" maxlength="80" placeholder="姓名或单位名称" class="lv-party-name" />
              <el-select v-model="item.partyKind" size="small" class="lv-party-kind">
                <el-option v-for="kind in partyKinds" :key="kind.value" :label="kind.label" :value="kind.value" />
              </el-select>
              <el-select v-model="item.level" size="small" filterable allow-create default-first-option clearable placeholder="等级" class="lv-party-level">
                <el-option v-for="lv in partyLevels" :key="lv.value" :label="lv.label" :value="lv.value" />
              </el-select>
              <button type="button" class="lv-ddl-row-del" title="删除该当事人" @click="removeParty(index)">
                <i class="el-icon-delete" />
              </button>
            </div>
            <div class="lv-party-line">
              <el-input v-model="item.phone" size="small" maxlength="40" placeholder="电话" class="lv-party-phone" />
              <el-input v-model="item.idCode" size="small" maxlength="40" placeholder="身份证号或统一社会信用代码" class="lv-party-id" />
              <el-input v-model="item.note" size="small" maxlength="200" placeholder="备注" class="lv-party-note" />
            </div>
          </div>
        </div>

        <div class="lv-ddl-editor">
          <div class="lv-section-title">
            关键期限
            <span class="en">DEADLINES</span>
            <span class="count">{{ form.deadlines.length }}</span>
            <el-button type="text" size="small" icon="el-icon-plus" class="lv-ddl-editor-add" @click="addFormDeadline">添加期限</el-button>
          </div>
          <div v-if="!form.deadlines.length" class="lv-ddl-editor-empty">
            暂无期限。可补充举证期限、开庭日期、上诉期等节点，到期前会在卡带与列表中提示。
          </div>
          <div v-for="(item, index) in form.deadlines" :key="item._key" class="lv-ddl-row">
            <el-select v-model="item.deadlineType" size="small" class="lv-ddl-row-type" placeholder="类型">
              <el-option v-for="t in deadlineTypes" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
            <el-input v-model="item.label" size="small" maxlength="50" placeholder="期限名称，如：举证期限届满" class="lv-ddl-row-label" />
            <el-input v-model="item.assignee" size="small" maxlength="64" placeholder="责任人（选填）" class="lv-ddl-row-assignee" />
            <el-date-picker
              v-model="item.date"
              type="date"
              size="small"
              value-format="yyyy-MM-dd"
              placeholder="选择日期"
              class="lv-ddl-row-date"
            />
            <el-checkbox v-if="isEdit" v-model="item.doneBool" size="small" class="lv-ddl-row-done">已完成</el-checkbox>
            <button type="button" class="lv-ddl-row-del" title="删除该期限" @click="removeFormDeadline(index)">
              <i class="el-icon-delete" />
            </button>
          </div>
        </div>
      </el-form>

      <div slot="footer">
        <el-button size="small" @click="dialogVisible = false">取 消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitForm">保 存</el-button>
      </div>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer :visible.sync="drawerVisible" size="560px" :with-header="false" append-to-body custom-class="lv-case-drawer">
      <div v-loading="detailLoading" class="lv-drawer">
        <template v-if="detail.id">
          <div class="lv-drawer-head">
            <div class="lv-drawer-title-wrap">
              <h3 class="lv-drawer-title">{{ detail.name }}</h3>
              <div class="lv-drawer-tags">
                <span class="lv-pill lv-pill--muted">{{ typeLabel(detail) }}</span>
                <span class="lv-pill" :class="statusPill(detail.status)">{{ statusLabel(detail.status) }}</span>
              </div>
            </div>
            <button type="button" class="lv-drawer-close" @click="drawerVisible = false">
              <i class="el-icon-close" />
            </button>
          </div>

          <div class="lv-meta">
            <span><em>负责律师</em>{{ detail.lawyerName || '—' }}</span>
            <span><em>{{ forumLabel(detailCategory(detail)) }}</em>{{ detail.court || '—' }}</span>
            <span><em>创建时间</em>{{ fmtTime(detail.createTime) }}</span>
          </div>
          <div v-if="detail.caseTypeCustom" class="lv-drawer-note">具体类型：{{ detail.caseTypeCustom }}</div>
          <div v-if="detail.note" class="lv-drawer-note">{{ detail.note }}</div>

          <div class="lv-drawer-section">
            <div class="lv-section-title">
              当事人
              <span class="en">PARTIES</span>
              <span class="count">{{ (detail.parties || []).length }}</span>
            </div>
            <div v-if="!(detail.parties || []).length" class="lv-drawer-empty">{{ detail.party || '未登记当事人' }}</div>
            <ul v-else class="lv-party-view">
              <li v-for="item in detail.parties" :key="item.id || item.name" class="lv-party-view-item">
                <span class="lv-pill lv-pill--muted">{{ item.role || '委托人' }}</span>
                <b>{{ item.name }}</b>
                <span>{{ item.partyKind || '个人' }}</span>
                <span v-if="item.level">{{ item.level }}</span>
                <span v-if="item.phone">{{ item.phone }}</span>
                <span v-if="item.idCode">{{ item.idCode }}</span>
                <span v-if="item.note" class="lv-party-view-note">{{ item.note }}</span>
              </li>
            </ul>
          </div>

          <div class="lv-drawer-section">
            <div class="lv-section-title">
              关键期限
              <span class="en">DEADLINES</span>
              <span class="count">{{ detail.deadlines.length }}</span>
              <el-button type="text" size="small" icon="el-icon-edit" class="lv-section-add" @click="openEdit(detail.id)">编辑期限</el-button>
            </div>
            <div v-if="!detail.deadlines.length" class="lv-empty lv-empty--inline">
              <span class="lv-empty-mark">期</span>
              <div class="lv-empty-title">暂无期限</div>
              <div class="lv-empty-desc">补充举证、开庭、上诉等节点后，到期前会自动提醒。</div>
              <div class="lv-empty-actions">
                <el-button size="small" icon="el-icon-edit" @click="openEdit(detail.id)">去添加期限</el-button>
              </div>
            </div>
            <ul v-else class="lv-ddl-list">
              <li v-for="item in sortedDetailDeadlines" :key="item.id" class="lv-ddl-item" :class="urgencyClass(item)">
                <div class="lv-ddl-item-main">
                  <span class="lv-ddl-item-label">{{ item.label || '未命名期限' }}</span>
                  <span class="lv-ddl-item-date lv-num">{{ dateOnly(item.date) }}</span>
                </div>
                <div class="lv-ddl-item-side">
                  <span v-if="item.done" class="lv-pill lv-pill--pass">已完成</span>
                  <span v-else class="lv-ddl-countdown">{{ dayText(item) }}</span>
                </div>
              </li>
            </ul>
          </div>

          <div class="lv-drawer-section">
            <div class="lv-section-title">
              利益冲突检查
              <span class="en">CONFLICT CHECK</span>
              <el-button
                size="small"
                icon="el-icon-search"
                class="lv-section-add"
                :loading="conflictLoading"
                :disabled="!conflictName"
                @click="runConflict"
              >检查当事人</el-button>
            </div>
            <div v-if="!conflictName" class="lv-drawer-empty">该案件未填写当事人，无法执行冲突检查</div>
            <div v-else-if="conflictError" class="lv-drawer-empty lv-danger-text">{{ conflictError }}</div>
            <div v-else-if="conflictResult === null" class="lv-drawer-empty">
              点击「检查当事人」检索是否有其他案件涉及「{{ conflictName }}」
            </div>
            <div v-else-if="conflictResult.length === 0" class="lv-conflict-pass">
              <i class="el-icon-circle-check" /> 未发现利益冲突：暂无其他案件涉及「{{ conflictName }}」
            </div>
            <div v-else class="lv-conflict-hit">
              <div class="lv-conflict-hit-title">
                <i class="el-icon-warning-outline" /> 本所已有 {{ conflictResult.length }} 个案件涉及该当事人
              </div>
              <button
                v-for="item in conflictResult"
                :key="item.id"
                type="button"
                class="lv-conflict-item"
                @click="openView(item.id)"
              >
                <span class="lv-conflict-name">{{ item.name }}</span>
                <span class="lv-conflict-meta">
                  <span>{{ typeLabel(item) }}</span>
                  <span>{{ item.party || '—' }}</span>
                  <span class="lv-pill" :class="statusPill(item.status)">{{ statusLabel(item.status) }}</span>
                </span>
              </button>
            </div>
          </div>

          <div class="lv-drawer-section">
            <div class="lv-section-title">
              关联产出
              <span class="en">LINKED OUTPUTS</span>
              <span class="lv-related-total">
                精算 {{ related.calc.length }} · 文书 {{ related.doc.length }} · 证据 {{ related.evidence.length }} · 合同 {{ related.contract.length }}
              </span>
            </div>

            <div class="lv-related-block">
              <div class="lv-related-head">
                <span class="lv-related-name"><i class="el-icon-s-data" /> 精算记录</span>
                <el-button type="text" size="small" @click="gotoCalc">去精算</el-button>
              </div>
              <el-table
                v-if="related.calc.length"
                :data="related.calc"
                size="mini"
                class="lv-dense-table"
                :show-header="true"
              >
                <el-table-column prop="title" label="标题" min-width="150" show-overflow-tooltip />
                <el-table-column label="合计" width="110" align="right">
                  <template slot-scope="sc">{{ money(sc.row.totalAmount) }}</template>
                </el-table-column>
                <el-table-column label="时间" width="130">
                  <template slot-scope="sc">{{ fmtTime(sc.row.createTime) }}</template>
                </el-table-column>
              </el-table>
              <div v-else class="lv-drawer-empty">本案暂无精算记录</div>
            </div>

            <div class="lv-related-block">
              <div class="lv-related-head">
                <span class="lv-related-name"><i class="el-icon-document" /> 文书</span>
                <el-button type="text" size="small" @click="gotoDraft">去文书</el-button>
              </div>
              <el-table v-if="related.doc.length" :data="related.doc" size="mini" class="lv-dense-table">
                <el-table-column prop="title" label="标题" min-width="150" show-overflow-tooltip />
                <el-table-column prop="status" label="状态" width="80" />
                <el-table-column label="时间" width="130">
                  <template slot-scope="sc">{{ fmtTime(sc.row.createTime) }}</template>
                </el-table-column>
              </el-table>
              <div v-else class="lv-drawer-empty">本案暂无文书</div>
            </div>

            <div class="lv-related-block">
              <div class="lv-related-head">
                <span class="lv-related-name"><i class="el-icon-folder-opened" /> 证据</span>
                <el-button type="text" size="small" @click="gotoEvidence">去证据链</el-button>
              </div>
              <el-table v-if="related.evidence.length" :data="related.evidence" size="mini" class="lv-dense-table">
                <el-table-column prop="name" label="名称" min-width="170" show-overflow-tooltip />
                <el-table-column prop="kind" label="种类" width="80" />
                <el-table-column label="核实" width="70" align="center">
                  <template slot-scope="sc">
                    <span :class="sc.row.verified === '1' || sc.row.verified === 1 ? 'lv-danger-text' : ''">
                      {{ sc.row.verified === '1' || sc.row.verified === 1 ? '已核实' : '待核实' }}
                    </span>
                  </template>
                </el-table-column>
              </el-table>
              <div v-else class="lv-drawer-empty">本案暂无证据</div>
            </div>

            <div class="lv-related-block">
              <div class="lv-related-head">
                <span class="lv-related-name"><i class="el-icon-tickets" /> 合同审查</span>
                <el-button type="text" size="small" @click="gotoContract">去审查</el-button>
              </div>
              <el-table v-if="related.contract.length" :data="related.contract" size="mini" class="lv-dense-table">
                <el-table-column prop="title" label="合同" min-width="150" show-overflow-tooltip />
                <el-table-column prop="status" label="状态" width="80" />
                <el-table-column label="时间" width="130">
                  <template slot-scope="sc">{{ fmtTime(sc.row.createTime) }}</template>
                </el-table-column>
              </el-table>
              <div v-else class="lv-drawer-empty">本案暂无合同审查</div>
            </div>
          </div>

          <div class="lv-drawer-foot">
            <el-button size="small" @click="drawerVisible = false">关 闭</el-button>
            <el-button size="small" type="primary" icon="el-icon-edit" @click="openEdit(detail.id)">编辑案件</el-button>
          </div>
        </template>
        <div v-else-if="!detailLoading" class="lv-drawer-loading">案件详情加载中…</div>
      </div>
    </el-drawer>
    <case-extract-dialog :visible.sync="aiVisible" mode="create" @applied="onAiApplied" />
  </div>
</template>

<script>
import {
  listCase,
  listLawyers,
  getCase,
  addCase,
  updateCase,
  delCase,
  getUpcomingDeadlines,
  checkConflict,
  addDeadline,
  updateDeadline,
  deleteDeadline
} from '@/api/lvheng/case'
import {
  CASE_CATEGORIES,
  PARTY_ROLES,
  PARTY_KINDS,
  PARTY_LEVELS,
  LEGACY_STAGES,
  defaultStage,
  findSubtypePath,
  formatCaseType,
  caseTypeLabel,
  forumLabel,
  legacyType,
  parseSubtypePath,
  stageLabel,
  stagePill,
  stagesFor,
  subtypeOptions
} from '@/lvheng/case-taxonomy'
import LvSkeleton from '@/components/LvSkeleton'
import CaseExtractDialog from './CaseExtractDialog'
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { listCalc } from '@/api/lvheng/calc'
import { listDocuments } from '@/api/lvheng/docgen'
import { listEvidence } from '@/api/lvheng/evidence'
import { listContract } from '@/api/lvheng/contract'

/** 期限节点类型（含合同履约三类，用于分类与看板筛选） */
const DEADLINE_TYPES = [
  { value: 'appeal', label: '上诉' },
  { value: 'evidence', label: '举证' },
  { value: 'hearing', label: '开庭' },
  { value: 'warranty', label: '质保' },
  { value: 'contract_expiry', label: '合同到期' },
  { value: 'payment', label: '付款' },
  { value: 'performance', label: '履约' },
  { value: 'other', label: '其他' }
]

let deadlineKeySeed = 0
let partyKeySeed = 0

/** 后端日期（yyyy-MM-dd HH:mm:ss / ISO）→ yyyy-MM-dd */
function dateOnly(value) {
  if (!value) return ''
  const text = String(value)
  if (/^\d{4}-\d{2}-\d{2}/.test(text)) return text.slice(0, 10)
  return text
}

/** 今天 0 点的时间戳（本地时区） */
function todayStamp() {
  const now = new Date()
  return new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
}

/** 距今天数：正数=未来，0=今天，负数=已过期 */
function daysUntil(value) {
  const text = dateOnly(value)
  if (!text) return null
  const parts = text.split('-')
  if (parts.length !== 3) return null
  const target = new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2])).getTime()
  if (isNaN(target)) return null
  return Math.round((target - todayStamp()) / 86400000)
}

export default {
  name: 'LvCaseList',
  components: { LvSkeleton, CaseExtractDialog },
  data() {
    return {
      categories: CASE_CATEGORIES,
      partyRoles: PARTY_ROLES,
      partyKinds: PARTY_KINDS,
      partyLevels: PARTY_LEVELS,
      cascaderProps: { checkStrictly: true, expandTrigger: 'hover' },
      deadlineTypes: DEADLINE_TYPES,
      lawyers: [],

      // 看板
      upcoming: [],
      upcomingLoading: false,
      upcomingError: '',

      // 列表
      list: [],
      total: 0,
      pages: 1,
      loading: false,
      listError: '',
      query: { pageNum: 1, pageSize: 10, name: '', caseCategory: '', status: '', lawyerId: null },
      // caseId -> 最近期限对象 / null
      deadlineMap: {},

      // 新建 / 编辑
      dialogVisible: false,
      aiVisible: false,
      saving: false,
      isEdit: false,
      form: this.blankForm(),
      rules: {
        name: [{ required: true, message: '请填写案件名', trigger: 'blur' }],
        caseCategory: [{ required: true, message: '请选择民事或刑事', trigger: 'change' }]
      },
      originalDeadlines: [],

      // 详情
      drawerVisible: false,
      detailLoading: false,
      detail: { deadlines: [] },
      related: { calc: [], doc: [], evidence: [], contract: [] },

      // 冲突检查
      conflictLoading: false,
      conflictResult: null,
      conflictError: ''
    }
  },
  computed: {
    hasFilter() {
      return !!(this.query.name || this.query.caseCategory || this.query.status || this.query.lawyerId)
    },
    filterStages() {
      const current = stagesFor(this.query.caseCategory || '')
      const extra = LEGACY_STAGES.filter((item) => !current.some((stage) => stage.value === item.value))
      return current.concat(extra)
    },
    courtColumnLabel() {
      return this.query.caseCategory === '刑事' ? '受理检察院' : '受理法院'
    },
    subtypeTree() {
      return subtypeOptions(this.form.caseCategory)
    },
    stageOptions() {
      const base = stagesFor(this.form.caseCategory || '民事')
      if (this.form.status && !base.some((item) => item.value === this.form.status)) {
        return [{ value: this.form.status, label: stageLabel(this.form.status) }].concat(base)
      }
      return base
    },
    formForumLabel() {
      return forumLabel(this.form.caseCategory)
    },
    customPlaceholder() {
      return this.form.caseCategory === '刑事' ? '可填写更具体的罪名' : '可填写更具体的类型，如某某类合同纠纷'
    },
    namedPartyCount() {
      return (this.form.parties || []).filter((item) => (item.name || '').trim()).length
    },
    conflictName() {
      const parties = (this.detail && this.detail.parties) || []
      const client = parties.filter((item) => item.role === '委托人' && item.name)[0]
      if (client) return client.name
      const any = parties.filter((item) => item.name)[0]
      if (any) return any.name
      return (this.detail && this.detail.party) || ''
    },
    emptyText() {
      return this.hasFilter ? '没有匹配的案件，试试调整筛选条件' : '还没有案件，先新建一件吧'
    },
    /** 看板按「N 天后」分组，按天数升序 */
    upcomingGroups() {
      const groups = {}
      this.upcoming.forEach((item) => {
        const days = daysUntil(item.date)
        let key
        if (days === null) return
        if (days < 0) key = 'overdue'
        else if (days === 0) key = '0'
        else key = String(days)
        if (!groups[key]) {
          groups[key] = {
            key: key,
            days: days,
            title: days < 0 ? '已过期' : (days === 0 ? '今天到期' : days + ' 天后'),
            items: []
          }
        }
        groups[key].items.push(item)
      })
      return Object.keys(groups)
        .map((key) => groups[key])
        .sort((a, b) => a.days - b.days)
    },
    sortedDetailDeadlines() {
      const list = (this.detail && this.detail.deadlines) || []
      return list.slice().sort((a, b) => {
        if (!!a.done !== !!b.done) return a.done ? 1 : -1
        return String(dateOnly(a.date)).localeCompare(String(dateOnly(b.date)))
      })
    },
    /** 卡带排序：按距今天数升序，无法解析的排最后 */
    upcomingSorted() {
      return this.upcoming.slice().sort((a, b) => {
        const da = daysUntil(a.date)
        const db = daysUntil(b.date)
        return (da === null ? 9999 : da) - (db === null ? 9999 : db)
      })
    },
    /** 7 天内（含今天）到期数 */
    statSoon() {
      return this.upcoming.filter((item) => {
        const days = daysUntil(item.date)
        return days !== null && days >= 0 && days <= 7
      }).length
    },
    /** 已过期数 */
    statOverdue() {
      return this.upcoming.filter((item) => {
        const days = daysUntil(item.date)
        return days !== null && days < 0
      }).length
    }
  },
  created() {
    this.loadUpcoming()
    this.loadLawyers()
    this.getList()
  },
  methods: {
    /** 联动流 ①：把当前案件带进精算（阶段 1 的 /lv/calc 会按 caseId 读档案） */
    openCalc(row) {
      useCurrentCaseStore().setCase(row)
      this.$router.push('/review/calc').catch(() => {})
    },
    /** 联动流 ①：把当前案件带进文书生成（证据清单由后端按 caseId 读取） */
    openDraft(row) {
      useCurrentCaseStore().setCase(row)
      this.$router.push('/doc/draft').catch(() => {})
    },
    money(v) {
      const n = Number(v)
      if (isNaN(n)) return v
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },

    /* ---------------- 字典 ---------------- */
    typeLabel(row) {
      // 阶段 4：一律显示中文（labor_arbitration → 劳动仲裁），不再暴露英文代码
      return caseTypeLabel(row)
    },
    statusLabel(value) {
      return stageLabel(value)
    },
    statusPill(value) {
      return stagePill(value)
    },
    detailCategory(row) {
      if (!row) return ''
      if (row.caseCategory) return row.caseCategory
      const legacy = legacyType(row.caseType)
      return legacy ? legacy.category : ''
    },
    forumLabel,
    /** 期限紧急度 → 卡带 pill 变体：超期 high / 3 天内 mid / 7 天内 seal / 其余 muted */
    pillClass(item) {
      const days = daysUntil(item && item.date)
      if (days === null) return 'lv-pill--muted'
      if (days < 0) return 'lv-pill--high'
      if (days <= 3) return 'lv-pill--mid'
      if (days <= 7) return 'lv-pill--seal'
      return 'lv-pill--muted'
    },

    /* ---------------- 日期 ---------------- */
    dateOnly,
    daysUntil,
    fmtTime(value) {
      if (!value) return '—'
      const text = String(value)
      if (text.length >= 16 && text.indexOf('T') === -1) return text.slice(0, 16)
      return text.replace('T', ' ').slice(0, 16)
    },
    /** 距今文案：已过期 N 天 / 今天到期 / N 天后 */
    dayText(item) {
      const days = daysUntil(item.date)
      if (days === null) return '—'
      if (days < 0) return '已过期 ' + Math.abs(days) + ' 天'
      if (days === 0) return '今天到期'
      return days + ' 天后'
    },
    /** 紧急度样式：红=已过期 / 橙=3 天内 / 黄=7 天内 / 常规 */
    urgencyClass(item) {
      const days = daysUntil(item && item.date)
      if (days === null) return 'is-normal'
      if (days < 0) return 'is-overdue'
      if (days <= 3) return 'is-urgent'
      if (days <= 7) return 'is-soon'
      return 'is-normal'
    },
    rowClass({ row }) {
      const near = this.nearestDeadline(row.id)
      if (near && near.days !== null && near.days <= 3) return 'lv-row-urgent'
      return ''
    },

    /* ---------------- 看板 ---------------- */
    loadUpcoming() {
      this.upcomingLoading = true
      this.upcomingError = ''
      getUpcomingDeadlines(30).then((res) => {
        this.upcoming = (res && res.data) || []
      }).catch((err) => {
        this.upcoming = []
        this.upcomingError = (err && err.message) || '网络异常，请稍后重试'
      }).finally(() => {
        this.upcomingLoading = false
      })
    },

    /* ---------------- 列表 ---------------- */
    getList() {
      this.loading = true
      this.listError = ''
      const params = { pageNum: this.query.pageNum, pageSize: this.query.pageSize }
      if (this.query.name && this.query.name.trim()) params.name = this.query.name.trim()
      if (this.query.caseCategory) params.caseCategory = this.query.caseCategory
      if (this.query.status) params.status = this.query.status
      if (this.query.lawyerId) params.lawyerId = this.query.lawyerId

      listCase(params).then((res) => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.pages = Math.max(1, Math.ceil(this.total / this.query.pageSize))
        this.loadRowDeadlines(this.list)
      }).catch((err) => {
        this.list = []
        this.total = 0
        this.pages = 1
        this.listError = (err && err.message) || '案件列表加载失败'
      }).finally(() => {
        this.loading = false
        // 数据换了以后让 el-table 重新量一遍，避免固定列与新行高错位留下残影
        this.$nextTick(() => {
          const t = this.$refs.caseTable
          if (t && typeof t.doLayout === 'function') t.doLayout()
        })
      })
    },
    handleQuery() {
      this.query.pageNum = 1
      this.getList()
    },
    onFilterCategory() {
      const allowed = stagesFor(this.query.caseCategory || '').some((item) => item.value === this.query.status)
      if (this.query.status && !allowed) this.query.status = ''
      this.handleQuery()
    },
    resetQuery() {
      this.query = { pageNum: 1, pageSize: this.query.pageSize, name: '', caseCategory: '', status: '', lawyerId: null }
      this.getList()
    },
    loadLawyers() {
      listLawyers().then((res) => {
        this.lawyers = (res && res.data) || []
      }).catch(() => {
        this.lawyers = []
      })
    },
    onPageChange(page) {
      this.query.pageNum = page
      this.getList()
    },
    onSizeChange(size) {
      this.query.pageSize = size
      this.query.pageNum = 1
      this.getList()
    },

    /**
     * 列表行不含期限，按 id 拉详情求「最近期限」。
     * 结果缓存进 deadlineMap（含 null），并发限制 4，避免一次打满接口。
     */
    loadRowDeadlines(rows) {
      const queue = (rows || []).filter(
        (row) => row && row.id != null && !Object.prototype.hasOwnProperty.call(this.deadlineMap, row.id)
      )
      if (!queue.length) return
      const run = () => {
        if (!queue.length) return Promise.resolve()
        const row = queue.shift()
        return getCase(row.id).then((res) => {
          const data = (res && res.data) || {}
          this.$set(this.deadlineMap, row.id, this.pickNearest(data.deadlines))
        }).catch(() => {
          // 失败也写 null，避免滚动/翻页时反复请求
          this.$set(this.deadlineMap, row.id, null)
        }).then(() => run())
      }
      const workers = []
      for (let i = 0; i < 4; i++) workers.push(run())
      return Promise.all(workers)
    },
    /** 取离今天最近的一条期限（优先未完成，其次按时间距离） */
    pickNearest(deadlines) {
      const arr = (deadlines || []).filter((item) => item && item.date).map((item) => {
        const days = daysUntil(item.date)
        return {
          id: item.id,
          label: item.label,
          date: item.date,
          dateOnly: dateOnly(item.date),
          done: !!item.done,
          days: days,
          dayText: days === null ? '—' : (days < 0 ? '已过期 ' + Math.abs(days) + ' 天' : (days === 0 ? '今天到期' : days + ' 天后'))
        }
      })
      if (!arr.length) return null
      const undone = arr.filter((item) => !item.done)
      const pool = undone.length ? undone : arr
      pool.sort((a, b) => {
        const da = a.days === null ? 99999 : Math.abs(a.days)
        const db = b.days === null ? 99999 : Math.abs(b.days)
        return da - db
      })
      return pool[0]
    },
    nearestDeadline(caseId) {
      return this.deadlineMap[caseId] || null
    },
    deadlineLoaded(caseId) {
      return Object.prototype.hasOwnProperty.call(this.deadlineMap, caseId)
    },

    /* ---------------- 表单 ---------------- */
    blankForm() {
      return {
        id: null,
        name: '',
        caseCategory: '民事',
        subtypePath: [],
        caseTypeCustom: '',
        lawyerId: null,
        court: '',
        status: '立案',
        note: '',
        parties: [this.blankParty()],
        deadlines: []
      }
    },
    blankParty(item) {
      return {
        _key: 'p' + (++partyKeySeed),
        role: (item && item.role) || '委托人',
        name: (item && item.name) || '',
        partyKind: (item && item.partyKind) || '个人',
        phone: (item && item.phone) || '',
        idCode: (item && item.idCode) || '',
        level: (item && item.level) || '',
        note: (item && item.note) || '',
        clientId: item && item.clientId ? item.clientId : null
      }
    },
    addParty() {
      this.form.parties.push(this.blankParty())
    },
    removeParty(index) {
      this.form.parties.splice(index, 1)
      if (!this.form.parties.length) this.form.parties.push(this.blankParty())
    },
    onCategoryChange() {
      this.form.subtypePath = []
      const stages = stagesFor(this.form.caseCategory)
      if (!stages.some((item) => item.value === this.form.status)) {
        this.form.status = defaultStage(this.form.caseCategory)
      }
    },
    blankDeadline(item) {
      return {
        _key: 'd' + (++deadlineKeySeed),
        id: item && item.id ? item.id : null,
        label: (item && item.label) || '',
        assignee: (item && item.assignee) || '',
        deadlineType: (item && item.deadlineType) || 'other',
        date: item ? dateOnly(item.date) : '',
        doneBool: !!(item && item.done),
        _snapshot: item ? { label: item.label || '', assignee: (item && item.assignee) || '', deadlineType: item.deadlineType || 'other', date: dateOnly(item.date), done: !!item.done } : null
      }
    },
    openAi() {
      this.aiVisible = true
    },
    onAiApplied(data) {
      this.getList()
      if (data && data.caseId) {
        this.$nextTick(() => this.openView(data.caseId))
      }
    },
    openCreate() {
      this.isEdit = false
      this.form = this.blankForm()
      this.form.deadlines = [this.blankDeadline()]
      this.originalDeadlines = []
      this.dialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.caseForm) this.$refs.caseForm.clearValidate()
      })
    },
    openEdit(caseId) {
      if (!caseId) return
      this.isEdit = true
      getCase(caseId).then((res) => {
        const data = (res && res.data) || {}
        const legacy = legacyType(data.caseType)
        const caseCategory = data.caseCategory || (legacy && legacy.category) || '民事'
        let subtype = data.caseSubtype || (legacy && legacy.subtype) || ''
        let subtypePath = parseSubtypePath(data.caseSubtypePath)
        if (!subtypePath.length) subtypePath = findSubtypePath(caseCategory, subtype)
        if (!subtypePath.length && legacy && legacy.path) subtypePath = legacy.path.slice()
        let caseTypeCustom = data.caseTypeCustom || ''
        if (subtype && !subtypePath.length && !caseTypeCustom) {
          caseTypeCustom = subtype
        }
        const parties = (data.parties || []).map((item) => this.blankParty(item))
        this.form = {
          id: data.id,
          name: data.name || '',
          caseCategory: caseCategory,
          subtypePath: subtypePath,
          caseTypeCustom: caseTypeCustom,
          lawyerId: data.lawyerId || null,
          court: data.court || '',
          status: data.status || defaultStage(caseCategory),
          note: data.note || '',
          parties: parties.length ? parties : [this.blankParty(data.party ? { name: data.party, role: '委托人' } : null)],
          deadlines: (data.deadlines || []).map((item) => this.blankDeadline(item))
        }
        this.originalDeadlines = (data.deadlines || []).map((item) => ({
          id: item.id,
          label: item.label || '',
          date: dateOnly(item.date),
          done: !!item.done
        }))
        this.dialogVisible = true
        this.$nextTick(() => {
          if (this.$refs.caseForm) this.$refs.caseForm.clearValidate()
        })
      }).catch(() => {
        // 拦截器已提示
      })
    },
    addFormDeadline() {
      this.form.deadlines.push(this.blankDeadline())
    },
    removeFormDeadline(index) {
      this.form.deadlines.splice(index, 1)
    },
    casePayload() {
      const path = this.form.subtypePath || []
      const subtype = path.length ? path[path.length - 1] : ''
      const custom = (this.form.caseTypeCustom || '').trim()
      const parties = (this.form.parties || []).filter((item) => (item.name || '').trim()).map((item) => ({
        role: item.role,
        name: item.name.trim(),
        partyKind: item.partyKind,
        phone: (item.phone || '').trim(),
        idCode: (item.idCode || '').trim(),
        level: (item.level || '').trim(),
        note: (item.note || '').trim(),
        clientId: item.clientId || null
      }))
      return {
        name: (this.form.name || '').trim(),
        caseCategory: this.form.caseCategory,
        caseSubtype: subtype,
        caseSubtypePath: path.length ? JSON.stringify(path) : '',
        caseTypeCustom: custom,
        caseType: subtype || custom || 'general',
        lawyerId: this.form.lawyerId || null,
        court: (this.form.court || '').trim(),
        status: this.form.status || defaultStage(this.form.caseCategory),
        note: (this.form.note || '').trim(),
        parties: parties
      }
    },
    submitForm() {
      if (!this.$refs.caseForm) return
      this.$refs.caseForm.validate((valid) => {
        if (!valid) return
        const path = this.form.subtypePath || []
        const custom = (this.form.caseTypeCustom || '').trim()
        if (!path.length && !custom) {
          this.$message.warning('请选择细分类型，或填写具体类型')
          return
        }
        const longLevel = (this.form.parties || []).filter((item) => (item.level || '').trim().length > 32)
        if (longLevel.length) {
          this.$message.warning('等级最多 32 个字')
          return
        }
        const bad = this.form.deadlines.filter((item) => (item.label && !item.date) || (!item.label && item.date))
        if (bad.length) {
          this.$message.warning('期限的名称与日期需要同时填写')
          return
        }
        const rows = this.form.deadlines.filter((item) => item.label && item.date)
        if (this.isEdit) this.saveEdit(rows)
        else this.saveCreate(rows)
      })
    },
    saveCreate(rows) {
      this.saving = true
      const payload = this.casePayload()
      payload.deadlines = rows.map((item) => ({ label: item.label.trim(), assignee: (item.assignee || '').trim(), date: item.date, deadlineType: item.deadlineType || 'other' }))
      addCase(payload).then((res) => {
        const created = (res && res.data) || {}
        this.$message.success('案件已创建' + (created.id ? '（#' + created.id + '）' : ''))
        this.dialogVisible = false
        this.deadlineMap = {}
        this.query.pageNum = 1
        this.getList()
        this.loadUpcoming()
        this.$emit('case-created', created.id)
      }).catch(() => {
        // 拦截器已提示
      }).finally(() => {
        this.saving = false
      })
    },
    saveEdit(rows) {
      this.saving = true
      const payload = this.casePayload()
      payload.id = this.form.id
      const caseId = this.form.id
      const keepIds = rows.filter((item) => item.id).map((item) => item.id)
      const removed = this.originalDeadlines.filter((item) => keepIds.indexOf(item.id) === -1)

      updateCase(payload).then(() => {
        const tasks = []
        // 删除已移除的期限
        removed.forEach((item) => {
          tasks.push(deleteDeadline(item.id))
        })
        // 新增行
        rows.filter((item) => !item.id).forEach((item) => {
          tasks.push(addDeadline(caseId, { label: item.label.trim(), assignee: (item.assignee || '').trim(), date: item.date, deadlineType: item.deadlineType || 'other' }))
        })
        // 已存在的期限：有变化才提交
        rows.filter((item) => item.id).forEach((item) => {
          const snap = item._snapshot || {}
          const nextLabel = item.label.trim()
          const nextType = item.deadlineType || 'other'
          const nextDone = item.doneBool ? 1 : 0
          const nextAssignee = (item.assignee || '').trim()
          const changed = snap.label !== nextLabel || snap.deadlineType !== nextType || snap.date !== item.date || (snap.done ? 1 : 0) !== nextDone || (snap.assignee || '') !== nextAssignee
          if (changed) {
            tasks.push(updateDeadline({ id: item.id, label: nextLabel, assignee: nextAssignee, date: item.date, done: nextDone, deadlineType: nextType }))
          }
        })
        return Promise.all(tasks)
      }).then(() => {
        this.$message.success('案件已更新')
        this.dialogVisible = false
        this.deadlineMap = {}
        this.getList()
        this.loadUpcoming()
        if (this.drawerVisible && this.detail.id === caseId) this.loadDetail(caseId)
      }).catch(() => {
        // 拦截器已提示
      }).finally(() => {
        this.saving = false
      })
    },
    handleDelete(row) {
      this.$confirm('确认删除案件「' + row.name + '」及其全部期限？该操作不可恢复。', '删除案件', {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return delCase(row.id)
      }).then(() => {
        this.$message.success('案件已删除')
        delete this.deadlineMap[row.id]
        this.deadlineMap = Object.assign({}, this.deadlineMap)
        if (this.drawerVisible && this.detail.id === row.id) this.drawerVisible = false
        if (this.list.length === 1 && this.query.pageNum > 1) this.query.pageNum -= 1
        this.getList()
        this.loadUpcoming()
      }).catch(() => {
        // 取消或接口失败（失败已由拦截器提示）
      })
    },

    /* ---------------- 详情抽屉 ---------------- */
    openView(caseId) {
      if (!caseId) return
      this.drawerVisible = true
      this.detail = { id: null, deadlines: [] }
      this.conflictResult = null
      this.conflictError = ''
      this.related = { calc: [], doc: [], evidence: [], contract: [] }
      this.loadDetail(caseId)
      this.loadRelated(caseId)
    },
    /** 关联产出：精算 / 文书 / 证据 / 合同，全部按 case_id 查（阶段 3 要求 2） */
    loadRelated(caseId) {
      const take = (promise, key, limit) => {
        promise.then((res) => {
          const rows = (res && (res.rows || (res.data && res.data.rows))) || []
          this.$set(this.related, key, rows.slice(0, limit || 5))
        }).catch(() => {
          this.$set(this.related, key, [])
        })
      }
      take(listCalc({ caseId, pageNum: 1, pageSize: 5 }), 'calc')
      take(listDocuments({ caseId, pageNum: 1, pageSize: 5 }), 'doc')
      take(listEvidence({ caseId, pageNum: 1, pageSize: 5 }), 'evidence')
      take(listContract({ caseId, pageNum: 1, pageSize: 5 }), 'contract')
    },
    gotoCalc() {
      useCurrentCaseStore().setCase(this.detail)
      this.drawerVisible = false
      this.$router.push('/review/calc')
    },
    gotoDraft() {
      useCurrentCaseStore().setCase(this.detail)
      this.drawerVisible = false
      this.$router.push('/doc/draft')
    },
    gotoEvidence() {
      useCurrentCaseStore().setCase(this.detail)
      this.drawerVisible = false
      this.$router.push('/case/evidence')
    },
    gotoContract() {
      useCurrentCaseStore().setCase(this.detail)
      this.drawerVisible = false
      this.$router.push('/review/contract')
    },
    loadDetail(caseId) {
      this.detailLoading = true
      getCase(caseId).then((res) => {
        const data = (res && res.data) || {}
        this.detail = {
          id: data.id,
          name: data.name || '',
          caseNo: data.caseNo || '',
          amount: data.amount,
          caseType: data.caseType || '',
          caseCategory: data.caseCategory || '',
          caseSubtype: data.caseSubtype || '',
          caseTypeCustom: data.caseTypeCustom || '',
          lawyerName: data.lawyerName || '',
          party: data.party || '',
          parties: data.parties || [],
          court: data.court || '',
          status: data.status || '',
          note: data.note || '',
          createTime: data.createTime,
          deadlines: data.deadlines || []
        }
        this.conflictResult = null
        this.conflictError = ''
        this.$set(this.deadlineMap, caseId, this.pickNearest(data.deadlines))
      }).catch((err) => {
        this.detail = { id: null, deadlines: [] }
        this.$message.error((err && err.message) || '案件详情加载失败')
      }).finally(() => {
        this.detailLoading = false
      })
    },
    runConflict() {
      const party = this.conflictName
      if (!party) {
        this.$message.warning('该案件未填写当事人')
        return
      }
      this.conflictLoading = true
      this.conflictError = ''
      this.conflictResult = null
      checkConflict(party).then((res) => {
        this.conflictResult = (res && res.data) || []
      }).catch((err) => {
        this.conflictResult = null
        this.conflictError = (err && err.message) || '冲突检查失败，请稍后重试'
      }).finally(() => {
        this.conflictLoading = false
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-case-page {
  /* theme.scss 里 .lv-toolbar-meta 只定义在 .lv-toolbar 后代，panel 头/脚里补一份 */
  .lv-toolbar-meta {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  /* .lv-foot-hint 目前只在 approval/My.vue 局部定义，这里补一份 */
  .lv-foot-hint {
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  /* ---------------- 工具栏 ---------------- */
  .lv-toolbar-input {
    width: 260px;
  }

  .lv-toolbar-select {
    width: 148px;
  }

  /* ---------------- 表格 ---------------- */
  .lv-case-table {
    width: 100%;
  }

  .lv-case-name {
    display: inline;
    padding: 0;
    border: 0;
    background: none;
    font-family: inherit;
    font-size: var(--lv-fs-body);
    font-weight: 550;
    color: var(--lv-ink);
    text-align: left;
    cursor: pointer;

    &:hover {
      color: var(--lv-seal);
      text-decoration: underline;
      text-underline-offset: 2px;
    }
  }

  .lv-case-note {
    margin-left: 6px;
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  .lv-danger-text {
    color: var(--lv-high);
  }

  .lv-ddl-cell {
    display: flex;
    flex-direction: column;
    gap: 1px;
    line-height: 1.35;
  }

  .lv-ddl-cell-date {
    font-size: var(--lv-fs-body);
    color: var(--lv-ink);
  }

  .lv-ddl-cell-days {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-3);
  }

  .lv-ddl-cell.is-overdue .lv-ddl-cell-days {
    color: var(--lv-high);
    font-weight: 600;
  }

  .lv-ddl-cell.is-urgent .lv-ddl-cell-days {
    color: var(--lv-mid);
    font-weight: 600;
  }

  .lv-ddl-cell.is-soon .lv-ddl-cell-days {
    color: var(--lv-seal);
  }

  ::v-deep .lv-row-urgent > td {
    background: var(--lv-high-bg);
  }

  .lv-table-empty {
    padding: 8px 0;
  }

  /* ---------------- 弹窗表单 ---------------- */
  .lv-full {
    width: 100%;
  }

  .lv-case-form {
    ::v-deep .el-form-item {
      margin-bottom: 16px;
    }
  }

  .lv-party-editor {
    margin-bottom: 8px;
    padding-top: 4px;
  }

  .lv-party-block {
    margin-bottom: 10px;
    padding-bottom: 8px;
    border-bottom: 1px dashed var(--lv-line-2);
  }

  .lv-party-line {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 8px;
  }

  .lv-party-role {
    flex: 0 0 120px;
  }

  .lv-party-name,
  .lv-party-note,
  .lv-party-id {
    flex: 1 1 auto;
    min-width: 0;
  }

  .lv-party-kind,
  .lv-party-level {
    flex: 0 0 96px;
  }

  .lv-party-phone {
    flex: 0 0 150px;
  }

  .lv-party-view {
    margin: 0;
    padding: 0;
    list-style: none;
  }

  .lv-party-view-item {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 8px;
    padding: 8px 0;
    border-bottom: 1px solid var(--lv-line-2);
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-2);

    b {
      font-size: var(--lv-fs-body);
      color: var(--lv-ink);
    }
  }

  .lv-party-view-note {
    color: var(--lv-ink-3);
  }

  .lv-ddl-editor {
    margin-top: 4px;
    padding-top: 14px;
    border-top: 1px dashed var(--lv-line-2);
  }

  .lv-ddl-editor-add {
    margin-left: auto;
  }

  .lv-ddl-editor-empty {
    padding: 12px 0;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  .lv-ddl-row {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-bottom: 10px;
  }

  .lv-ddl-row-label {
    flex: 1 1 auto;
    min-width: 0;
  }

  .lv-ddl-row-assignee {
    flex: 0 0 132px;
  }

  .lv-ddl-row-type {
    flex: 0 0 108px;
  }

  .lv-ddl-row-date {
    flex: 0 0 168px;
  }

  .lv-ddl-row-done {
    flex: 0 0 auto;
  }

  .lv-ddl-row-del {
    flex: 0 0 auto;
    width: 28px;
    height: 28px;
    padding: 0;
    border: 1px solid transparent;
    border-radius: var(--lv-r-xs);
    background: none;
    color: var(--lv-ink-4);
    cursor: pointer;

    &:hover {
      color: var(--lv-high);
      border-color: var(--lv-line-2);
      background: var(--lv-high-bg);
    }
  }

  /* ---------------- 详情抽屉 ---------------- */
  .lv-drawer {
    display: flex;
    flex-direction: column;
    min-height: 100%;
    padding: 18px 22px 16px;
  }

  .lv-drawer-head {
    display: flex;
    align-items: flex-start;
    gap: 12px;
    padding-bottom: 14px;
    margin-bottom: 14px;
    border-bottom: 1px solid var(--lv-line-2);
  }

  .lv-drawer-title-wrap {
    flex: 1 1 auto;
    min-width: 0;
  }

  .lv-drawer-title {
    margin: 0 0 8px;
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-h3);
    font-weight: 600;
    line-height: 1.4;
    color: var(--lv-ink);
  }

  .lv-drawer-tags {
    display: flex;
    align-items: center;
    gap: 6px;
    flex-wrap: wrap;
  }

  .lv-drawer-close {
    flex: 0 0 auto;
    width: 28px;
    height: 28px;
    padding: 0;
    border: 0;
    border-radius: var(--lv-r-xs);
    background: none;
    font-size: 15px;
    color: var(--lv-ink-4);
    cursor: pointer;

    &:hover {
      color: var(--lv-ink);
      background: var(--lv-surface-2);
    }
  }

  .lv-drawer-note {
    padding: 8px 10px;
    margin-top: 10px;
    font-size: var(--lv-fs-meta);
    line-height: 1.75;
    color: var(--lv-ink-3);
    background: var(--lv-surface-2);
    border-radius: var(--lv-r-sm);
  }

  .lv-drawer-section {
    margin-top: 18px;
  }

  .lv-section-add {
    margin-left: auto;
  }

  .lv-drawer-empty {
    padding: 10px 0;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  .lv-empty--inline {
    padding: 20px 12px;
  }

  .lv-ddl-list {
    margin: 0;
    padding: 0;
    list-style: none;
    border-top: 1px solid var(--lv-line-2);
  }

  .lv-ddl-item {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 9px 0;
    border-bottom: 1px solid var(--lv-line-2);
  }

  .lv-ddl-item-main {
    flex: 1 1 auto;
    min-width: 0;
  }

  .lv-ddl-item-label {
    display: block;
    font-size: var(--lv-fs-body);
    color: var(--lv-ink);
  }

  .lv-ddl-item-date {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  .lv-ddl-item-side {
    flex: 0 0 auto;
  }

  .lv-ddl-countdown {
    font-size: var(--lv-fs-meta);
    font-weight: 600;
    font-variant-numeric: tabular-nums;
    color: var(--lv-ink-3);
  }

  .lv-ddl-item.is-overdue .lv-ddl-countdown {
    color: var(--lv-high);
  }

  .lv-ddl-item.is-urgent .lv-ddl-countdown {
    color: var(--lv-mid);
  }

  .lv-ddl-item.is-soon .lv-ddl-countdown {
    color: var(--lv-seal);
  }

  .lv-conflict-pass {
    display: flex;
    align-items: center;
    gap: 6px;
    padding: 10px 12px;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-pass);
    background: var(--lv-pass-bg);
    border-radius: var(--lv-r-sm);

    i {
      font-size: 13px;
    }
  }

  .lv-conflict-hit {
    padding: 10px 12px;
    background: var(--lv-high-bg);
    border-radius: var(--lv-r-sm);
  }

  .lv-conflict-hit-title {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-bottom: 8px;
    font-size: var(--lv-fs-meta);
    font-weight: 600;
    color: var(--lv-high);
  }

  .lv-conflict-item {
    display: block;
    width: 100%;
    padding: 8px 10px;
    margin-bottom: 6px;
    text-align: left;
    border: 1px solid var(--lv-line);
    border-radius: var(--lv-r-xs);
    background: var(--lv-surface);
    cursor: pointer;

    &:last-child {
      margin-bottom: 0;
    }

    &:hover {
      border-color: var(--lv-seal-line);
      background: var(--lv-seal-soft);
    }
  }

  .lv-conflict-name {
    display: block;
    font-size: var(--lv-fs-body);
    font-weight: 550;
    color: var(--lv-ink);
  }

  .lv-conflict-meta {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-3);
  }

  .lv-drawer-loading {
    padding: 24px 0;
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  .lv-drawer-foot {
    display: flex;
    justify-content: flex-end;
    gap: 10px;
    padding-top: 16px;
    margin-top: auto;
  }

  @media (max-width: 1100px) {
    .lv-toolbar-input,
    .lv-toolbar-select {
      width: 100%;
    }
  }
}
</style>

<style lang="scss">
/* 抽屉 / 对话框挂到 body 上，需非 scoped 样式；标题与内边距节奏由 theme.scss 统一 */
.lv-case-drawer.el-drawer {
  .el-drawer__body {
    overflow: auto;
    padding: 0;
    background: var(--lv-surface);
  }
}

.lv-case-dialog.el-dialog {
  border-radius: var(--lv-r-lg);
}
</style>
