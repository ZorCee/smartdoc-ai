<template>
  <el-drawer v-model="visible" title="📋 系统 AOP 操作审计日志" size="920px">
    <!-- 1. 顶部筛选栏 -->
    <div class="log-toolbar">
      <el-select
          v-model="moduleFilter"
          placeholder="按业务模块筛选（全部）"
          clearable
          style="width: 220px;"
          @change="handleFilterChange"
      >
        <el-option label="知识库管理" value="知识库管理" />
        <el-option label="文档引擎" value="文档引擎" />
        <el-option label="RAG问答" value="RAG问答" />
        <el-option label="RAG检索实验室" value="RAG检索实验室" />
      </el-select>
      <el-button icon="Refresh" @click="loadLogs">刷新日志</el-button>
    </div>

    <!-- 2. 审计日志表格 -->
    <el-table v-loading="loading" :data="logList" stripe border size="small" style="width: 100%;">
      <el-table-column prop="module" label="业务模块" width="120" />
      <el-table-column prop="action" label="操作类型" width="120" />
      <el-table-column prop="username" label="操作人" width="100" />
      <el-table-column prop="requestMethod" label="方式" width="75">
        <template #default="{ row }">
          <el-tag size="small" :type="row.requestMethod === 'DELETE' ? 'danger' : 'primary'">
            {{ row.requestMethod }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="requestUrl" label="请求路径" min-width="160" show-overflow-tooltip />
      <el-table-column label="耗时" width="85">
        <template #default="{ row }">
          <el-tag size="small" :type="row.costTime >= 500 ? 'warning' : 'success'" effect="plain">
            {{ row.costTime }} ms
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="75">
        <template #default="{ row }">
          <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">
            {{ row.status === 1 ? '成功' : '异常' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="操作时间" width="160" />
    </el-table>

    <!-- 3. 物理分页条 -->
    <div class="log-pagination">
      <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadLogs"
          @size-change="handleFilterChange"
      />
    </div>
  </el-drawer>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import request from '../utils/request'

const props = defineProps({
  modelValue: Boolean
})
const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const loading = ref(false)
const logList = ref([])
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const moduleFilter = ref('')

const loadLogs = async () => {
  loading.value = true
  try {
    const res = await request.get('/api/log/page', {
      params: {
        pageNum: pageNum.value,
        pageSize: pageSize.value,
        module: moduleFilter.value || undefined
      }
    })
    const pageData = res.data || {}
    logList.value = pageData.records || []
    total.value = pageData.total || 0
  } finally {
    loading.value = false
  }
}

const handleFilterChange = () => {
  pageNum.value = 1
  loadLogs()
}

watch(
    () => props.modelValue,
    (open) => {
      if (open) loadLogs()
    }
)
</script>

<style scoped>
.log-toolbar {
  display: flex;
  justify-content: space-between;
  margin-bottom: 12px;
}
.log-pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>