<template>
  <el-dialog
    title="发起审批"
    :visible.sync="innerVisible"
    width="720px"
    top="7vh"
    append-to-body
    :close-on-click-modal="false"
    @open="handleOpen"
  >
    <div v-loading="typesLoading" class="lv-apply">
      <p class="lv-page-sub lv-apply-tip">
        带 <em class="lv-req">*</em> 的为必填项。选择审批类型后，表单字段由该类型的配置动态生成，字段值仅做存储与条件判断。
      </p>
      <el-form ref="form" :model="form" :rules="rules" size="small" label-width="96px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="审批类型" prop="typeCode">
              <el-select
                v-model="form.typeCode"
                filterable
                placeholder="选择审批类型"
                class="lv-field-full"
                :disabled="!!defaultTypeCode"
                @change="handleTypeChange"
              >
                <template v-if="groupedTypes.length">
                  <el-option-group
                    v-for="group in groupedTypes"
                    :key="group.code"
                    :label="group.name"
                  >
                    <el-option
                      v-for="type in group.types"
                      :key="type.code"
                      :label="type.name"
                      :value="type.code"
                      :disabled="Number(type.enabled) === 0"
                    >
                      <span class="lv-option-main">{{ type.name }}</span>
                      <span class="lv-option-hint">{{ nodeCount(type) }} 级审批</span>
                    </el-option>
                  </el-option-group>
                </template>
                <template v-else>
                  <el-option
                    v-for="type in typeOptions"
                    :key="type.code"
                    :label="type.name"
                    :value="type.code"
                    :disabled="Number(type.enabled) === 0"
                  />
                </template>
              </el-select>
              <div v-if="typeLoadingError" class="lv-field-tip">
                审批类型加载失败，可直接输入类型编码：
                <el-input v-model="form.typeCode" size="mini" class="lv-manual-code" placeholder="如 leave / expense" />
              </div>
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="审批标题" prop="title">
              <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="一句话说明这次要批什么" />
            </el-form-item>
          </el-col>

          <el-col v-if="currentType && currentType.remark" :span="24">
            <el-form-item label="说明">
              <span class="lv-page-sub lv-field-note">{{ currentType.remark }}</span>
            </el-form-item>
          </el-col>

          <!-- 动态字段：常规字段左右两栏，多行文本占满整行 -->
          <el-col
            v-for="field in fields"
            :key="field.key"
            :span="field.type === 'textarea' ? 24 : 12"
          >
            <el-form-item
              :label="field.label || field.key"
              :prop="'formData.' + field.key"
            >
              <el-input
                v-if="!field.type || field.type === 'text'"
                v-model="form.formData[field.key]"
                :placeholder="field.placeholder || ('填写' + (field.label || field.key))"
                maxlength="200"
              />

              <el-input
                v-else-if="field.type === 'textarea'"
                v-model="form.formData[field.key]"
                type="textarea"
                :rows="3"
                maxlength="500"
                show-word-limit
                :placeholder="field.placeholder || ('填写' + (field.label || field.key))"
              />

              <el-select
                v-else-if="field.type === 'select'"
                v-model="form.formData[field.key]"
                filterable
                clearable
                placeholder="请选择"
                class="lv-field-full"
              >
                <el-option v-for="opt in (field.options || [])" :key="opt" :label="opt" :value="opt" />
              </el-select>

              <el-date-picker
                v-else-if="field.type === 'date'"
                v-model="form.formData[field.key]"
                type="date"
                value-format="yyyy-MM-dd"
                placeholder="选择日期"
                class="lv-field-full"
              />

              <el-input-number
                v-else-if="field.type === 'number'"
                v-model="form.formData[field.key]"
                :min="0"
                :controls="false"
                class="lv-field-full"
              />

              <el-input-number
                v-else-if="field.type === 'amount'"
                v-model="form.formData[field.key]"
                :min="0"
                :precision="2"
                :step="1000"
                class="lv-field-full"
              />

              <template v-else>
                <el-input
                  v-model="form.formData[field.key]"
                  :placeholder="fieldHint(field)"
                  maxlength="100"
                />
                <div class="lv-page-sub lv-field-tip">{{ fieldHint(field) }}</div>
              </template>
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="加急">
              <el-switch v-model="form.urgent" :active-value="1" :inactive-value="0" />
              <span class="lv-page-sub lv-inline-tip">加急单会排在审批列表最前面</span>
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="抄送">
              <el-select
                v-if="!membersFailed"
                v-model="form.ccUserIds"
                multiple
                filterable
                clearable
                collapse-tags
                placeholder="可选择抄送人（可空）"
                class="lv-field-full"
                :loading="membersLoading"
              >
                <el-option
                  v-for="user in members"
                  :key="user.userId"
                  :label="user.userName + (user.deptName ? '（' + user.deptName + '）' : '')"
                  :value="user.userId"
                />
              </el-select>
              <template v-else>
                <el-input v-model="ccManual" placeholder="成员列表加载失败，可填抄送人用户 ID，逗号分隔（可空）" />
                <div class="lv-page-sub lv-field-tip">例如：2101,2102</div>
              </template>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
    </div>

    <span slot="footer">
      <el-button size="small" @click="innerVisible = false">取消</el-button>
      <el-button size="small" type="primary" :loading="submitting" @click="submit">提交审批</el-button>
    </span>
  </el-dialog>
</template>

<script>
import { listApprovalTypes, getApprovalType, applyApproval, listMemberOptions } from '@/api/lvheng/approval'
import {
  GROUP_NAMES,
  flattenTypes,
  typesOfGroup,
  formFields,
  nodeCount,
  parseJson
} from './status'

/**
 * 发起审批对话框：按类型 formSchema 动态渲染表单。
 *
 * 已知限制（后端暂无数据源，已在此处退化并在文档中记录）：
 *   - user / case / dept 三种字段没有候选接口，退化为文本输入；
 *   - formSchema 的 key 即 formData 的键，后端只做存储与条件判断，不做字段校验。
 */
export default {
  name: 'LvApplyDialog',
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    /** 只允许发起某一分组的类型（biz / hr / fin）；空串表示全部 */
    groupCode: {
      type: String,
      default: ''
    },
    /** 预设类型编码，传了就不允许切类型 */
    defaultTypeCode: {
      type: String,
      default: ''
    }
  },
  data () {
    return {
      typesLoading: false,
      typeLoadingError: false,
      typesPayload: null,
      typeLoading: false,
      currentType: null,
      submitting: false,
      membersLoading: false,
      membersFailed: false,
      members: [],
      ccManual: '',
      form: {
        typeCode: '',
        title: '',
        formData: {},
        urgent: 0,
        ccUserIds: []
      },
      rules: {}
    }
  },
  computed: {
    innerVisible: {
      get () {
        return this.visible
      },
      set (val) {
        this.$emit('update:visible', val)
      }
    },
    typeOptions () {
      return typesOfGroup(this.typesPayload, this.groupCode)
    },
    groupedTypes () {
      if (this.groupCode) {
        return []
      }
      const all = flattenTypes(this.typesPayload)
      const groups = []
      all.forEach(function (type) {
        const code = type.groupCode || 'biz'
        let group = null
        groups.forEach(function (item) {
          if (item.code === code) {
            group = item
          }
        })
        if (!group) {
          group = { code: code, name: type.groupName || GROUP_NAMES[code] || code, types: [] }
          groups.push(group)
        }
        group.types.push(type)
      })
      return groups
    },
    fields () {
      if (!this.currentType) {
        return []
      }
      return formFields(this.currentType)
    }
  },
  watch: {
    defaultTypeCode (val) {
      if (val) {
        this.form.typeCode = val
        this.loadType(val)
      }
    }
  },
  methods: {
    nodeCount,
    fieldHint (field) {
      const type = field && field.type
      if (type === 'user') {
        return '暂无人员选择器，请填写用户 ID 或姓名'
      }
      if (type === 'case') {
        return '暂无案件选择器，请填写案件编号或名称'
      }
      if (type === 'dept') {
        return '暂无部门选择器，请填写部门名称'
      }
      return '填写' + ((field && field.label) || '内容')
    },
    handleOpen () {
      this.resetForm()
      if (!this.typesPayload) {
        this.loadTypes()
      } else {
        this.applyDefaultType()
      }
      if (!this.members.length && !this.membersFailed) {
        this.loadMembers()
      }
    },
    resetForm () {
      this.form = {
        typeCode: this.defaultTypeCode || '',
        title: '',
        formData: {},
        urgent: 0,
        ccUserIds: []
      }
      this.ccManual = ''
      this.currentType = null
      this.rules = {}
      if (this.$refs.form) {
        this.$refs.form.clearValidate()
      }
    },
    applyDefaultType () {
      if (this.defaultTypeCode) {
        this.loadType(this.defaultTypeCode)
      }
    },
    loadTypes () {
      this.typesLoading = true
      this.typeLoadingError = false
      listApprovalTypes().then((res) => {
        this.typesPayload = (res && res.data) || null
        this.applyDefaultType()
      }).catch(() => {
        this.typesPayload = null
        this.typeLoadingError = true
      }).finally(() => {
        this.typesLoading = false
      })
    },
    loadType (code) {
      if (!code) {
        return
      }
      const cached = flattenTypes(this.typesPayload).filter(function (type) {
        return type.code === code
      })[0]
      if (cached) {
        this.useType(cached)
        // 列表返回的 schema 可能是字符串，再取一次详情拿已解析版本（失败就用缓存）
        this.typeLoading = true
        getApprovalType(code).then((res) => {
          const data = (res && res.data) || null
          if (data && data.type) {
            const merged = Object.assign({}, cached, {
              formSchema: data.formSchema || cached.formSchema,
              flowSchema: data.flowSchema || cached.flowSchema
            })
            this.useType(merged)
          }
        }).catch(() => {}).finally(() => {
          this.typeLoading = false
        })
        return
      }
      this.typeLoading = true
      getApprovalType(code).then((res) => {
        const data = (res && res.data) || null
        if (data && data.type) {
          this.useType(Object.assign({ groupName: data.groupName }, data.type, {
            formSchema: data.formSchema || data.type.formSchema,
            flowSchema: data.flowSchema || data.type.flowSchema
          }))
        }
      }).catch(() => {
        this.currentType = null
      }).finally(() => {
        this.typeLoading = false
      })
    },
    useType (type) {
      this.currentType = type
      const fields = formFields(type)
      const data = {}
      const rules = {}
      fields.forEach(function (field) {
        data[field.key] = field.type === 'number' || field.type === 'amount' ? undefined : ''
        if (field.required) {
          rules['formData.' + field.key] = [{
            required: true,
            message: '请填写' + (field.label || field.key),
            trigger: field.type === 'select' || field.type === 'date' ? 'change' : 'blur'
          }]
        }
      })
      this.form.formData = data
      this.rules = Object.assign({
        typeCode: [{ required: true, message: '请选择审批类型', trigger: 'change' }],
        title: [{ required: true, message: '请填写审批标题', trigger: 'blur' }]
      }, rules)
      if (!this.form.title && type) {
        this.form.title = type.name + ' · ' + this.todayText()
      }
    },
    todayText () {
      const now = new Date()
      const m = now.getMonth() + 1
      const d = now.getDate()
      return now.getFullYear() + '-' + (m < 10 ? '0' + m : m) + '-' + (d < 10 ? '0' + d : d)
    },
    handleTypeChange (code) {
      this.form.formData = {}
      this.rules = {}
      this.loadType(code)
    },
    loadMembers () {
      this.membersLoading = true
      listMemberOptions().then((res) => {
        const rows = (res && res.data) || []
        this.members = rows.map(function (row) {
          return {
            userId: Number(row.userId),
            userName: row.userName || ('用户 #' + row.userId),
            deptName: row.deptName || ''
          }
        }).filter(function (row) {
          return !!row.userId
        })
        this.membersFailed = !this.members.length
      }).catch(() => {
        this.members = []
        this.membersFailed = true
      }).finally(() => {
        this.membersLoading = false
      })
    },
    manualCcIds () {
      return String(this.ccManual || '')
        .split(/[,，\\s]+/)
        .map(function (item) { return Number(item) })
        .filter(function (num) { return !isNaN(num) && num > 0 })
    },
    submit () {
      this.$refs.form.validate((valid) => {
        if (!valid) {
          return
        }
        const payload = {
          typeCode: this.form.typeCode,
          title: this.form.title,
          formData: Object.assign({}, this.form.formData),
          urgent: Number(this.form.urgent) === 1 ? 1 : 0,
          ccUserIds: this.membersFailed ? this.manualCcIds() : this.form.ccUserIds
        }
        Object.keys(payload.formData).forEach((key) => {
          if (payload.formData[key] === undefined || payload.formData[key] === null) {
            delete payload.formData[key]
          }
        })
        this.submitting = true
        applyApproval(payload).then((res) => {
          const data = (res && res.data) || {}
          this.$message({ message: '审批已提交，等待审批人处理', type: 'success' })
          this.innerVisible = false
          this.$emit('applied', data)
        }).catch(() => {}).finally(() => {
          this.submitting = false
        })
      })
    },
    /* 供外部（如带预设表单数据）复用 */
    presetFormData (code, formData) {
      this.form.typeCode = code
      this.loadType(code)
      this.$nextTick(() => {
        this.form.formData = Object.assign({}, this.form.formData, parseJson(formData, {}))
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-apply {
  max-height: 64vh;
  overflow-y: auto;
  padding-right: 6px;

  /* 两栏表单：列高不一致时也保持一致的纵向节奏 */
  ::v-deep .el-form-item {
    margin-bottom: 16px;
  }
}

.lv-apply-tip {
  margin: 0 0 14px;
}

.lv-req {
  font-style: normal;
  color: var(--lv-high);
}

.lv-field-note {
  display: block;
  margin-top: 0;
  line-height: 1.7;
}

.lv-field-full {
  width: 100%;
}

.lv-field-tip {
  margin-top: 3px;
  line-height: 1.6;
}

.lv-inline-tip {
  margin-left: 10px;
  vertical-align: middle;
}

.lv-manual-code {
  width: 160px;
  margin-top: 4px;
}

.lv-option-main {
  float: left;
  font-size: var(--lv-fs-body);
}

.lv-option-hint {
  float: right;
  margin-left: 14px;
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
}

.lv-muted {
  font-size: var(--lv-fs-meta);
  line-height: 1.7;
  color: var(--lv-ink-4);
}

@media (max-width: 720px) {
  .lv-apply ::v-deep .el-col-12 {
    width: 100%;
  }
}
</style>
