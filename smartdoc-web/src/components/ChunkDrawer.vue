<template>
  <el-drawer v-model="visible" :title="`🧩 文档切片透视：${docName}`" size="520px">
    <div v-loading="loading" class="chunk-drawer-body">
      <el-empty v-if="!loading && chunkList.length === 0" description="该文档暂无切片（请重新上传文档以触发切片）" />

      <el-card
          v-for="c in chunkList"
          :key="c.id"
          class="chunk-card"
          :class="{ 'chunk-disabled': c.status === 0 }"
          shadow="hover"
      >
        <div class="chunk-card-header">
          <div class="header-left">
            <el-tag size="small" :type="c.status === 0 ? 'info' : 'warning'">切片 #{{ c.chunkIndex }}</el-tag>
            <span class="char-count">{{ c.charCount }} 字符</span>
            <el-tag v-if="c.status === 0" size="small" type="danger" effect="plain">已禁用</el-tag>
          </div>
          <div class="header-right">
            <el-button
                v-if="editingId !== c.id"
                type="primary"
                link
                size="small"
                icon="Edit"
                @click="startEdit(c)"
            >
              编辑
            </el-button>
            <el-switch
                :model-value="c.status !== 0"
                size="small"
                inline-prompt
                active-text="启用"
                inactive-text="禁用"
                @change="(val) => handleToggleStatus(c, val)"
            />
          </div>
        </div>

        <!-- 编辑态 vs 展示态 -->
        <div v-if="editingId === c.id" class="edit-box">
          <el-input v-model="editContent" type="textarea" :rows="4" />
          <div class="edit-actions">
            <el-button size="small" @click="editingId = null">取消</el-button>
            <el-button size="small" type="primary" :loading="saving" @click="saveEdit(c)">保存修改</el-button>
          </div>
        </div>
        <div v-else class="chunk-content">{{ c.content }}</div>
      </el-card>
    </div>
  </el-drawer>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const props = defineProps({
  modelValue: Boolean,
  docId: Number,
  docName: String
})
const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const loading = ref(false)
const saving = ref(false)
const chunkList = ref([])
const editingId = ref(null)
const editContent = ref('')

const loadChunks = async () => {
  if (!props.docId) return
  loading.value = true
  try {
    const res = await request.get(`/api/doc/chunks/${props.docId}`)
    chunkList.value = res.data || []
  } finally {
    loading.value = false
  }
}

watch(
    () => [props.modelValue, props.docId],
    ([open, id]) => {
      if (open && id) {
        editingId.value = null
        loadChunks()
      }
    }
)

const handleToggleStatus = async (chunk, enabled) => {
  const newStatus = enabled ? 1 : 0
  await request.put(`/api/doc/chunk/${chunk.id}/status`, null, { params: { status: newStatus } })
  chunk.status = newStatus
  ElMessage.success(enabled ? '已启用该切片参与检索' : '已禁用该切片')
}

const startEdit = (chunk) => {
  editingId.value = chunk.id
  editContent.value = chunk.content
}

const saveEdit = async (chunk) => {
  if (!editContent.value.trim()) {
    ElMessage.warning('切片内容不能为空')
    return
  }
  saving.value = true
  try {
    await request.put(`/api/doc/chunk/${chunk.id}`, { content: editContent.value })
    chunk.content = editContent.value.trim()
    chunk.charCount = chunk.content.length
    editingId.value = null
    ElMessage.success('切片内容已更新')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.chunk-drawer-body {
  min-height: 200px;
}
.chunk-card {
  margin-bottom: 12px;
  transition: opacity 0.2s;
}
.chunk-disabled {
  opacity: 0.55;
  background-color: #f8fafc;
}
.chunk-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.header-left,
.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.char-count {
  font-size: 12px;
  color: #64748b;
}
.chunk-content {
  font-size: 13px;
  line-height: 1.6;
  color: #334155;
  white-space: pre-wrap;
}
.edit-box {
  margin-top: 6px;
}
.edit-actions {
  margin-top: 8px;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>